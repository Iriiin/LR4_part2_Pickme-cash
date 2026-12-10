package org.ticket.office.controller;

import javafx.beans.property.ReadOnlyDoubleWrapper;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import lombok.RequiredArgsConstructor;
import org.ticket.office.billing.TicketOffice;
import org.ticket.office.data.TicketDataGenerator;
import org.ticket.office.exception.DataAccessException;
import org.ticket.office.exception.DuplicateTicketException;
import org.ticket.office.exception.InsufficientFundsException;
import org.ticket.office.exception.InvalidEmailException;
import org.ticket.office.exception.InvalidPassException;
import org.ticket.office.exception.InvalidPhoneException;
import org.ticket.office.exception.InvalidPromoCodeException;
import org.ticket.office.exception.InvalidTicketException;
import org.ticket.office.exception.PassExpiredException;
import org.ticket.office.exception.PromoCodeExpiredException;
import org.ticket.office.exception.TicketNotFoundException;
import org.ticket.office.model.ConcertTicket;
import org.ticket.office.model.CorporateTicket;
import org.ticket.office.model.FanZonePass;
import org.ticket.office.model.IndividualTicket;
import org.ticket.office.model.PromoCode;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Контроллер (C в MVC): связывает окно (View, main_view.fxml) с сервисным слоем (Model: TicketOffice).
 * Здесь нет SQL и формул цены — только чтение формы, вызовы TicketOffice и обновление экрана.
 * Обе кассы приходят через конструктор (Dependency Injection), его генерирует Lombok.
 */
@RequiredArgsConstructor
public class MainController {

    private static final String TYPE_INDIVIDUAL = "Физическое лицо";
    private static final String TYPE_CORPORATE = "Компания";
    private static final String CHANNEL_EMAIL = "E-mail";
    private static final String CHANNEL_SMS = "SMS";
    private static final Locale RU = Locale.forLanguageTag("ru");
    private static final PseudoClass PAID = PseudoClass.getPseudoClass("paid");

    /** Концерт -> базовая цена: при выборе концерта цена подставляется в поле, её можно изменить. */
    private static final Map<String, Double> CONCERTS = new LinkedHashMap<>();

    static {
        CONCERTS.put("Рок-фестиваль 'Гром'", 2000.0);
        CONCERTS.put("Джаз-вечер 'Blue Note'", 3500.0);
        CONCERTS.put("Поп-концерт 'Звёзды FM'", 2500.0);
        CONCERTS.put("Классика в парке", 1800.0);
    }

    private final TicketOffice emailOffice;
    private final TicketOffice smsOffice;

    /** Данные таблицы. TableView следит за этим списком и перерисовывается сам при любом изменении. */
    private final ObservableList<TicketRow> rows = FXCollections.observableArrayList();

    /** Флажок формы -> опция, которую он добавляет. */
    private final Map<CheckBox, FanZonePass> optionBoxes = new LinkedHashMap<>();

    // ---------- Таблица ----------
    @FXML private TableView<TicketRow> table;
    @FXML private TableColumn<TicketRow, String> emailColumn;
    @FXML private TableColumn<TicketRow, String> phoneColumn;
    @FXML private TableColumn<TicketRow, String> ownerColumn;
    @FXML private TableColumn<TicketRow, String> typeColumn;
    @FXML private TableColumn<TicketRow, String> eventColumn;
    @FXML private TableColumn<TicketRow, String> zoneColumn;
    @FXML private TableColumn<TicketRow, Number> seatsColumn;
    @FXML private TableColumn<TicketRow, String> optionsColumn;
    @FXML private TableColumn<TicketRow, String> promoColumn;
    @FXML private TableColumn<TicketRow, Number> priceColumn;
    @FXML private TableColumn<TicketRow, String> statusColumn;

    // ---------- Форма регистрации ----------
    @FXML private TextField emailField;
    @FXML private TextField phoneField;
    @FXML private TextField ownerField;
    @FXML private ComboBox<String> concertBox;
    @FXML private TextField baseCostField;
    @FXML private ComboBox<String> typeBox;
    @FXML private ComboBox<String> zoneBox;
    @FXML private TextField seatsField;
    @FXML private CheckBox earlyCheck;
    @FXML private CheckBox meetGreetCheck;
    @FXML private CheckBox merchCheck;
    @FXML private TextField promoCodeField;
    @FXML private TextField promoDiscountField;
    @FXML private TextField balanceField;

    // ---------- Оплата ----------
    @FXML private TextField payEmailField;
    @FXML private ComboBox<String> channelBox;
    @FXML private TextField topUpField;

    // ---------- Аналитика ----------
    @FXML private Label customersLabel;
    @FXML private Label paidLabel;
    @FXML private Label forecastLabel;
    @FXML private Label revenueLabel;
    @FXML private Label averageLabel;

    /**
     * FXMLLoader вызывает этот метод сам, когда все @FXML-поля уже заполнены.
     */
    @FXML
    private void initialize() {
        setupTable();
        setupForm();
        refresh();
    }

    // ======================= Настройка =======================

    private void setupTable() {
        emailColumn.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().email()));
        phoneColumn.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().ticket().getPhone()));
        ownerColumn.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().ticket().getOwnerName()));
        typeColumn.setCellValueFactory(c -> new ReadOnlyStringWrapper(
                c.getValue().ticket() instanceof CorporateTicket ? "Корпоративный" : "Личный"));
        eventColumn.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().ticket().getEventName()));
        zoneColumn.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().ticket().getZoneType()));
        seatsColumn.setCellValueFactory(c -> new ReadOnlyIntegerWrapper(
                c.getValue().ticket() instanceof CorporateTicket corp ? corp.getSeatsCount() : 1));
        optionsColumn.setCellValueFactory(c -> new ReadOnlyStringWrapper(optionNames(c.getValue().ticket())));
        promoColumn.setCellValueFactory(c -> new ReadOnlyStringWrapper(promoText(c.getValue().ticket())));
        priceColumn.setCellValueFactory(c -> new ReadOnlyDoubleWrapper(c.getValue().ticket().calculateFinalPrice()));
        statusColumn.setCellValueFactory(c -> new ReadOnlyStringWrapper(
                c.getValue().ticket().isPaid() ? "Оплачен" : "Не оплачен"));

        priceColumn.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(Number value, boolean empty) {
                super.updateItem(value, empty);
                setText(empty || value == null ? null : money(value.doubleValue()));
            }
        });

        // Оплаченные строки подсвечиваются (стиль .table-row-cell:paid в styles.css)
        table.setRowFactory(view -> new TableRow<>() {
            @Override
            protected void updateItem(TicketRow item, boolean empty) {
                super.updateItem(item, empty);
                pseudoClassStateChanged(PAID, !empty && item != null && item.ticket().isPaid());
            }
        });

        table.setItems(rows);
        table.setPlaceholder(new Label("В базе пока нет покупателей"));

        // Выбор строки подставляет её email в панель оплаты
        table.getSelectionModel().selectedItemProperty().addListener((obs, oldRow, row) -> {
            if (row != null) {
                payEmailField.setText(row.email());
            }
        });
    }

    private void setupForm() {
        concertBox.setItems(FXCollections.observableArrayList(CONCERTS.keySet()));
        concertBox.valueProperty().addListener((obs, oldValue, concert) -> {
            if (concert != null) {
                baseCostField.setText(String.valueOf(CONCERTS.get(concert)));
            }
        });

        typeBox.setItems(FXCollections.observableArrayList(TYPE_INDIVIDUAL, TYPE_CORPORATE));
        // Поле «мест» активно только для компании
        typeBox.valueProperty().addListener((obs, oldValue, type) -> {
            boolean corporate = TYPE_CORPORATE.equals(type);
            seatsField.setDisable(!corporate);
            if (!corporate) {
                seatsField.setText("1");
            }
        });

        zoneBox.setItems(FXCollections.observableArrayList(
                ConcertTicket.DANCE_FLOOR, ConcertTicket.FAN_ZONE, ConcertTicket.VIP));
        channelBox.setItems(FXCollections.observableArrayList(CHANNEL_EMAIL, CHANNEL_SMS));
        channelBox.setValue(CHANNEL_EMAIL);

        bindOption(earlyCheck, new FanZonePass("EARLY", "Ранний вход", 800.0));
        bindOption(meetGreetCheck, new FanZonePass("MEET-GREET", "Meet & Greet с артистом", 2500.0));
        bindOption(merchCheck, new FanZonePass("MERCH", "Памятный мерч", 1200.0));

        clearForm();
    }

    private void bindOption(CheckBox box, FanZonePass option) {
        box.setText(option.getName() + " (+" + money(option.getCost()) + " руб.)");
        optionBoxes.put(box, option);
    }

    // ======================= Обработчики кнопок =======================

    @FXML
    private void onRegister() {
        try {
            ConcertTicket ticket = buildTicketFromForm();
            String email = emailField.getText();
            emailOffice.registerTicket(email, ticket);

            String key = email.trim().toLowerCase(Locale.ROOT);
            clearForm();
            refresh();
            selectRow(key);
            showInfo("Покупатель зарегистрирован",
                    ticket.getOwnerName() + " (" + key + ") сохранён в базе.\n"
                            + "Стоимость билета: " + money(ticket.calculateFinalPrice()) + " руб.");
        } catch (NumberFormatException e) {
            showWarning("Неверное число", e.getMessage());
        } catch (InvalidTicketException | InvalidEmailException | InvalidPhoneException
                 | InvalidPassException | InvalidPromoCodeException e) {
            showWarning("Некорректные данные", e.getMessage());
        } catch (DuplicateTicketException e) {
            showError("Покупатель уже зарегистрирован", e.getMessage());
        } catch (PassExpiredException | PromoCodeExpiredException e) {
            showWarning("Срок действия истёк", e.getMessage());
        } catch (UnsupportedOperationException | IllegalArgumentException e) {
            showWarning("Нельзя оформить билет", e.getMessage());
        } catch (DataAccessException e) {
            showError("Ошибка базы данных", e.getMessage());
        }
    }

    @FXML
    private void onPay() {
        boolean sms = CHANNEL_SMS.equals(channelBox.getValue());
        TicketOffice office = sms ? smsOffice : emailOffice;
        String email = payEmailField.getText();
        try {
            ConcertTicket ticket = office.findByEmail(email);
            double price = ticket.calculateFinalPrice();
            double balanceBefore = ticket.getBalance();

            office.processPaymentByEmail(email);

            String contact = sms
                    ? "по SMS на номер " + ticket.getPhone()
                    : "по e-mail на адрес " + email.trim().toLowerCase(Locale.ROOT);
            refresh();
            selectRow(email.trim().toLowerCase(Locale.ROOT));
            showInfo("Оплата проведена",
                    ticket.getOwnerName() + "\n"
                            + "Списано: " + money(price) + " руб.\n"
                            + "Остаток на счёте: " + money(balanceBefore - price) + " руб.\n"
                            + "Чек отправлен " + contact + ".");
        } catch (TicketNotFoundException e) {
            showError("Покупатель не найден", e.getMessage());
        } catch (InsufficientFundsException e) {
            showWarning("Недостаточно средств", e.getMessage() + "\nПополните счёт и повторите оплату.");
        } catch (InvalidEmailException e) {
            showWarning("Некорректный email", e.getMessage());
        } catch (IllegalStateException e) {
            showInfo("Оплата не нужна", e.getMessage());
        } catch (DataAccessException e) {
            showError("Ошибка базы данных", e.getMessage());
        }
    }

    @FXML
    private void onTopUp() {
        String email = payEmailField.getText();
        try {
            double amount = parseDouble(topUpField, "Сумма пополнения");
            emailOffice.topUpBalance(email, amount);
            topUpField.clear();
            refresh();
            selectRow(email.trim().toLowerCase(Locale.ROOT));
            showInfo("Счёт пополнен", "На счёт " + email.trim() + " зачислено " + money(amount) + " руб.");
        } catch (NumberFormatException e) {
            showWarning("Неверное число", e.getMessage());
        } catch (TicketNotFoundException e) {
            showError("Покупатель не найден", e.getMessage());
        } catch (InvalidEmailException | IllegalArgumentException e) {
            showWarning("Нельзя пополнить счёт", e.getMessage());
        } catch (DataAccessException e) {
            showError("Ошибка базы данных", e.getMessage());
        }
    }

    @FXML
    private void onGenerate() {
        try {
            int before = emailOffice.getRegisteredCount();
            new TicketDataGenerator(System.nanoTime()).fill(emailOffice, 10);
            refresh();
            showInfo("Готово", "Добавлено покупателей: " + (emailOffice.getRegisteredCount() - before));
        } catch (DataAccessException | IllegalStateException e) {
            showError("Не удалось сгенерировать покупателей", e.getMessage());
        }
    }

    @FXML
    private void onClear() {
        clearForm();
    }

    @FXML
    private void onRefresh() {
        refresh();
    }

    // ======================= Работа с формой =======================

    /**
     * Собирает билет из полей формы. Все проверки данных выполняют конструкторы модели
     * и бросают свои исключения — контроллер их не дублирует.
     */
    private ConcertTicket buildTicketFromForm() throws PassExpiredException, PromoCodeExpiredException {
        double baseCost = parseDouble(baseCostField, "Базовая стоимость");
        String event = concertBox.getValue() == null ? "" : concertBox.getValue();

        ConcertTicket ticket;
        if (TYPE_CORPORATE.equals(typeBox.getValue())) {
            ticket = CorporateTicket.builder()
                    .ownerName(ownerField.getText())
                    .phone(phoneField.getText())
                    .eventName(event)
                    .baseCost(baseCost)
                    .zoneType(zoneBox.getValue())
                    .seatsCount(parseInt(seatsField, "Количество мест"))
                    .build();
        } else {
            ticket = IndividualTicket.builder()
                    .ownerName(ownerField.getText())
                    .phone(phoneField.getText())
                    .eventName(event)
                    .baseCost(baseCost)
                    .zoneType(zoneBox.getValue())
                    .build();
        }

        for (Map.Entry<CheckBox, FanZonePass> entry : optionBoxes.entrySet()) {
            if (entry.getKey().isSelected()) {
                ticket.addOption(entry.getValue());
            }
        }

        String promo = promoCodeField.getText().trim();
        if (!promo.isEmpty()) {
            double discount = parseDouble(promoDiscountField, "Скидка, %");
            ticket.applyPromo(new PromoCode(promo.toUpperCase(Locale.ROOT), discount, null));
        }

        if (!balanceField.getText().isBlank()) {
            ticket.topUp(parseDouble(balanceField, "Сумма на счёте"));
        }
        return ticket;
    }

    private void clearForm() {
        emailField.clear();
        phoneField.clear();
        ownerField.clear();
        concertBox.getSelectionModel().selectFirst();
        typeBox.setValue(TYPE_INDIVIDUAL);
        zoneBox.setValue(ConcertTicket.DANCE_FLOOR);
        seatsField.setText("1");
        optionBoxes.keySet().forEach(box -> box.setSelected(false));
        promoCodeField.clear();
        promoDiscountField.clear();
        balanceField.clear();
    }

    /**
     * Перечитывает базу и обновляет таблицу и панель аналитики (методы Stream API из TicketOffice).
     */
    private void refresh() {
        try {
            List<TicketRow> fresh = emailOffice.findAllCustomers().entrySet().stream()
                    .map(entry -> new TicketRow(entry.getKey(), entry.getValue()))
                    .toList();
            rows.setAll(fresh);

            customersLabel.setText(String.valueOf(fresh.size()));
            paidLabel.setText(String.valueOf(emailOffice.countPaid()));
            forecastLabel.setText(money(emailOffice.calculateTotalRevenue()) + " руб.");
            revenueLabel.setText(money(emailOffice.calculatePaidRevenue()) + " руб.");
            averageLabel.setText(money(emailOffice.calculateAverageCheck()) + " руб.");
        } catch (DataAccessException e) {
            showError("Ошибка базы данных", e.getMessage());
        }
    }

    private void selectRow(String email) {
        rows.stream()
                .filter(row -> row.email().equals(email))
                .findFirst()
                .ifPresent(row -> {
                    table.getSelectionModel().select(row);
                    table.scrollTo(row);
                });
    }

    // ======================= Вспомогательное =======================

    private static double parseDouble(TextField field, String name) {
        String text = field.getText().trim().replace(',', '.').replace(" ", "");
        try {
            return Double.parseDouble(text);
        } catch (NumberFormatException e) {
            throw new NumberFormatException("Поле «" + name + "»: значение «" + field.getText() + "» не является числом.");
        }
    }

    private static int parseInt(TextField field, String name) {
        try {
            return Integer.parseInt(field.getText().trim());
        } catch (NumberFormatException e) {
            throw new NumberFormatException("Поле «" + name + "»: значение «" + field.getText() + "» не является целым числом.");
        }
    }

    private static String optionNames(ConcertTicket ticket) {
        String names = ticket.getAppliedOptions().stream()
                .map(FanZonePass::getName)
                .collect(Collectors.joining(", "));
        return names.isEmpty() ? "—" : names;
    }

    private static String promoText(ConcertTicket ticket) {
        PromoCode promo = ticket.getAppliedPromo();
        return promo == null ? "—" : promo.getCode() + " (−" + Math.round(promo.getDiscountPercent()) + " %)";
    }

    private static String money(double value) {
        return String.format(RU, "%,.2f", value);
    }

    private void showInfo(String header, String text) {
        showAlert(Alert.AlertType.INFORMATION, header, text);
    }

    private void showWarning(String header, String text) {
        showAlert(Alert.AlertType.WARNING, header, text);
    }

    private void showError(String header, String text) {
        showAlert(Alert.AlertType.ERROR, header, text);
    }

    /**
     * Модальное окно: пока его не закроют, основное окно недоступно (showAndWait).
     */
    private void showAlert(Alert.AlertType type, String header, String text) {
        Alert alert = new Alert(type);
        alert.setTitle("Pickme-cash");
        alert.setHeaderText(header);
        alert.setContentText(text);
        if (table.getScene() != null) {
            alert.initOwner(table.getScene().getWindow());
            // Окна сообщений — в тех же розово-белых цветах, что и главное окно
            alert.getDialogPane().getStylesheets().addAll(table.getScene().getStylesheets());
        }
        alert.showAndWait();
    }
}
