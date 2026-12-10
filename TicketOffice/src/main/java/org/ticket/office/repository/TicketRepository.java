package org.ticket.office.repository;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ticket.office.exception.DataAccessException;
import org.ticket.office.model.ConcertTicket;
import org.ticket.office.model.CorporateTicket;
import org.ticket.office.model.FanZonePass;
import org.ticket.office.model.IndividualTicket;
import org.ticket.office.model.PromoCode;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Слой доступа к данным (Repository): весь SQL и JDBC проекта находятся только здесь.
 * Касса (billing) и модели (model) не импортируют java.sql.
 */
@RequiredArgsConstructor
public class TicketRepository {

    private static final String TYPE_INDIVIDUAL = "INDIVIDUAL";
    private static final String TYPE_CORPORATE = "CORPORATE";

    // ---------- SQL-запросы: только параметры «?», никакой склейки строк ----------

    private static final String INSERT_TICKET = """
            INSERT INTO tickets (email, phone, owner_name, ticket_type, event_name, zone_type, base_cost,
                                 seats_count, promo_code, promo_discount, promo_expiration, balance, paid)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;
    private static final String INSERT_OPTION = """
            INSERT INTO ticket_options (ticket_email, option_code, option_name, option_cost, option_expiration)
            VALUES (?, ?, ?, ?, ?)
            """;
    private static final String SELECT_TICKET_BY_EMAIL = "SELECT * FROM tickets WHERE email = ?";
    private static final String SELECT_OPTIONS_BY_EMAIL = "SELECT * FROM ticket_options WHERE ticket_email = ? ORDER BY id";
    private static final String SELECT_ALL_TICKETS = "SELECT * FROM tickets ORDER BY email";
    private static final String SELECT_ALL_OPTIONS = "SELECT * FROM ticket_options ORDER BY id";
    private static final String EXISTS_BY_EMAIL = "SELECT 1 FROM tickets WHERE email = ?";
    private static final String COUNT_TICKETS = "SELECT COUNT(*) FROM tickets";
    private static final String SELECT_EMAILS = "SELECT email FROM tickets ORDER BY email LIMIT ?";
    private static final String SELECT_EMAILS_BY_PAID = "SELECT email FROM tickets WHERE paid = ? ORDER BY email LIMIT ?";
    private static final String UPDATE_PAYMENT = "UPDATE tickets SET balance = ?, paid = ? WHERE email = ?";

    @NonNull
    private final String jdbcUrl;
    @NonNull
    private final String user;
    @NonNull
    private final String password;

    private Connection getConnection() throws SQLException {
        return DriverManager.getConnection(jdbcUrl, user, password);
    }

    // ======================= Схема =======================

    /**
     * Читает schema.sql из src/main/resources и выполняет его команды по очереди.
     */
    public void initDatabase() {
        String script = readResource("schema.sql");
        try (Connection conn = getConnection()) {
            for (String sql : script.split(";")) {
                if (!sql.isBlank()) {
                    try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                        stmt.execute();
                    }
                }
            }
        } catch (SQLException e) {
            throw new DataAccessException("Не удалось создать таблицы из schema.sql", e);
        }
    }

    private String readResource(String name) {
        try (InputStream in = getClass().getClassLoader().getResourceAsStream(name)) {
            if (in == null) {
                throw new DataAccessException("Файл " + name + " не найден в src/main/resources");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new DataAccessException("Не удалось прочитать " + name, e);
        }
    }

    // ======================= Запись =======================

    /**
     * Сохраняет билет и все его опции одной транзакцией: либо записывается всё, либо ничего.
     */
    public void save(String email, ConcertTicket ticket) {
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false); // начало транзакции
            try (PreparedStatement ticketStmt = conn.prepareStatement(INSERT_TICKET);
                 PreparedStatement optionStmt = conn.prepareStatement(INSERT_OPTION)) {

                fillTicketParameters(ticketStmt, email, ticket);
                ticketStmt.executeUpdate();

                for (FanZonePass option : ticket.getAppliedOptions()) {
                    optionStmt.setString(1, email);
                    optionStmt.setString(2, option.getCode());
                    optionStmt.setString(3, option.getName());
                    optionStmt.setDouble(4, option.getCost());
                    setDate(optionStmt, 5, option.getExpirationDate());
                    optionStmt.addBatch(); // копим INSERT-ы и отправляем одним пакетом
                }
                optionStmt.executeBatch();

                conn.commit(); // всё прошло — фиксируем
            } catch (SQLException e) {
                conn.rollback(); // ошибка — отменяем всё, что успели записать
                throw e;
            }
        } catch (SQLException e) {
            throw new DataAccessException("Не удалось сохранить билет для " + email, e);
        }
    }

    private void fillTicketParameters(PreparedStatement stmt, String email, ConcertTicket ticket) throws SQLException {
        boolean corporate = ticket instanceof CorporateTicket;
        PromoCode promo = ticket.getAppliedPromo();

        stmt.setString(1, email);
        stmt.setString(2, ticket.getPhone());
        stmt.setString(3, ticket.getOwnerName());
        stmt.setString(4, corporate ? TYPE_CORPORATE : TYPE_INDIVIDUAL);
        stmt.setString(5, ticket.getEventName());
        stmt.setString(6, ticket.getZoneType());
        stmt.setDouble(7, ticket.getBaseCost());
        stmt.setInt(8, corporate ? ((CorporateTicket) ticket).getSeatsCount() : 1);
        stmt.setString(9, promo == null ? null : promo.getCode());
        stmt.setDouble(10, promo == null ? 0.0 : promo.getDiscountPercent());
        setDate(stmt, 11, promo == null ? null : promo.getExpirationDate());
        stmt.setDouble(12, ticket.getBalance());
        stmt.setBoolean(13, ticket.isPaid());
    }

    /**
     * Сохраняет результат оплаты: новый баланс и отметку «оплачено».
     */
    public void updatePayment(String email, double balance, boolean paid) {
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(UPDATE_PAYMENT)) {
            stmt.setDouble(1, balance);
            stmt.setBoolean(2, paid);
            stmt.setString(3, email);
            if (stmt.executeUpdate() == 0) {
                throw new DataAccessException("Билет " + email + " не найден при обновлении оплаты");
            }
        } catch (SQLException e) {
            throw new DataAccessException("Не удалось сохранить оплату для " + email, e);
        }
    }

    // ======================= Чтение =======================

    /**
     * Ищет билет по email и подгружает его опции из второй таблицы.
     */
    public Optional<ConcertTicket> findByEmail(String email) {
        try (Connection conn = getConnection();
             PreparedStatement ticketStmt = conn.prepareStatement(SELECT_TICKET_BY_EMAIL)) {
            ticketStmt.setString(1, email);
            try (ResultSet rs = ticketStmt.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                ConcertTicket ticket = mapTicket(rs);
                try (PreparedStatement optionStmt = conn.prepareStatement(SELECT_OPTIONS_BY_EMAIL)) {
                    optionStmt.setString(1, email);
                    try (ResultSet optionRs = optionStmt.executeQuery()) {
                        while (optionRs.next()) {
                            ticket.restoreOption(mapOption(optionRs));
                        }
                    }
                }
                applyPaidState(ticket, rs);
                return Optional.of(ticket);
            }
        } catch (SQLException e) {
            throw new DataAccessException("Не удалось найти билет по email " + email, e);
        }
    }

    /**
     * Все билеты для аналитики (без email).
     */
    public List<ConcertTicket> findAll() {
        return new ArrayList<>(findAllByEmail().values());
    }

    /**
     * Все билеты вместе с email, по алфавиту — для таблицы в окне администратора.
     * Ровно два запроса — билеты и все опции, а не отдельный запрос опций
     * на каждый билет (проблема «N+1»).
     */
    public Map<String, ConcertTicket> findAllByEmail() {
        Map<String, ConcertTicket> tickets = new LinkedHashMap<>();
        Map<String, Boolean> paidFlags = new LinkedHashMap<>();
        Map<String, Double> balances = new LinkedHashMap<>();
        try (Connection conn = getConnection()) {
            try (PreparedStatement stmt = conn.prepareStatement(SELECT_ALL_TICKETS);
                 ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    String email = rs.getString("email");
                    tickets.put(email, mapTicket(rs));
                    paidFlags.put(email, rs.getBoolean("paid"));
                    balances.put(email, rs.getDouble("balance"));
                }
            }
            try (PreparedStatement stmt = conn.prepareStatement(SELECT_ALL_OPTIONS);
                 ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    ConcertTicket ticket = tickets.get(rs.getString("ticket_email"));
                    if (ticket != null) {
                        ticket.restoreOption(mapOption(rs));
                    }
                }
            }
        } catch (SQLException e) {
            throw new DataAccessException("Не удалось прочитать список билетов", e);
        }
        tickets.forEach((email, ticket) -> applyPaidState(ticket, balances.get(email), paidFlags.get(email)));
        return tickets;
    }

    public boolean existsByEmail(String email) {
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(EXISTS_BY_EMAIL)) {
            stmt.setString(1, email);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new DataAccessException("Не удалось проверить email " + email, e);
        }
    }

    public int count() {
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(COUNT_TICKETS);
             ResultSet rs = stmt.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        } catch (SQLException e) {
            throw new DataAccessException("Не удалось посчитать билеты", e);
        }
    }

    /**
     * Первые limit email-адресов (по алфавиту).
     */
    public List<String> findEmails(int limit) {
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(SELECT_EMAILS)) {
            stmt.setInt(1, limit);
            return readEmails(stmt);
        } catch (SQLException e) {
            throw new DataAccessException("Не удалось прочитать email", e);
        }
    }

    /**
     * Первые limit email-адресов оплаченных (paid = true) или неоплаченных билетов.
     */
    public List<String> findEmailsByPaid(boolean paid, int limit) {
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(SELECT_EMAILS_BY_PAID)) {
            stmt.setBoolean(1, paid);
            stmt.setInt(2, limit);
            return readEmails(stmt);
        } catch (SQLException e) {
            throw new DataAccessException("Не удалось прочитать email", e);
        }
    }

    private List<String> readEmails(PreparedStatement stmt) throws SQLException {
        List<String> emails = new ArrayList<>();
        try (ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                emails.add(rs.getString("email"));
            }
        }
        return emails;
    }

    // ======================= Строка таблицы -> объект =======================

    /**
     * Восстанавливает нужного наследника через обычный конструктор:
     * проверки модели срабатывают и при чтении, «битая» запись не превратится в объект молча.
     */
    private ConcertTicket mapTicket(ResultSet rs) throws SQLException {
        String type = rs.getString("ticket_type");
        ConcertTicket ticket;
        if (TYPE_CORPORATE.equals(type)) {
            ticket = new CorporateTicket(
                    rs.getString("owner_name"),
                    rs.getString("phone"),
                    rs.getString("event_name"),
                    rs.getDouble("base_cost"),
                    rs.getString("zone_type"),
                    rs.getInt("seats_count"));
        } else {
            ticket = new IndividualTicket(
                    rs.getString("owner_name"),
                    rs.getString("phone"),
                    rs.getString("event_name"),
                    rs.getDouble("base_cost"),
                    rs.getString("zone_type"));
        }
        String promoCode = rs.getString("promo_code");
        if (promoCode != null) {
            ticket.restorePromo(new PromoCode(promoCode, rs.getDouble("promo_discount"),
                    rs.getObject("promo_expiration", LocalDate.class)));
        }
        return ticket;
    }

    private FanZonePass mapOption(ResultSet rs) throws SQLException {
        return new FanZonePass(
                rs.getString("option_code"),
                rs.getString("option_name"),
                rs.getDouble("option_cost"),
                rs.getObject("option_expiration", LocalDate.class));
    }

    private void applyPaidState(ConcertTicket ticket, ResultSet rs) throws SQLException {
        applyPaidState(ticket, rs.getDouble("balance"), rs.getBoolean("paid"));
    }

    private void applyPaidState(ConcertTicket ticket, double balance, boolean paid) {
        if (balance > 0) {
            ticket.topUp(balance);
        }
        ticket.setPaid(paid);
    }

    private void setDate(PreparedStatement stmt, int index, LocalDate date) throws SQLException {
        if (date == null) {
            stmt.setNull(index, Types.DATE);
        } else {
            stmt.setObject(index, date);
        }
    }
}
