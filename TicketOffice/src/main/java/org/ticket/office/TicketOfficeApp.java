package org.ticket.office;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.stage.Stage;
import org.ticket.office.billing.TicketOffice;
import org.ticket.office.controller.MainController;
import org.ticket.office.data.TicketDataGenerator;
import org.ticket.office.repository.TicketRepository;
import org.ticket.office.service.impl.EmailNotification;
import org.ticket.office.service.impl.SmsNotification;

import java.io.IOException;
import java.net.URL;

/**
 * Окно администратора TicketOffice (аналог SkyServiceApp).
 * Жизненный цикл JavaFX: init() -> start(Stage) -> ... окно работает ... -> stop().
 */
public class TicketOfficeApp extends Application {

    private static final String JDBC_URL = "jdbc:h2:./data/ticketoffice_db";
    private static final String DB_USER = "sa";
    private static final String DB_PASSWORD = "";
    private static final int DEMO_CUSTOMERS = 20;

    private TicketOffice emailOffice;
    private TicketOffice smsOffice;
    private Exception startupError;

    /**
     * Вызывается первым, в фоновом потоке JavaFX-Launcher, до появления окна.
     * Здесь нельзя создавать окна и элементы интерфейса — только подготовка данных.
     */
    @Override
    public void init() {
        try {
            TicketRepository repository = new TicketRepository(JDBC_URL, DB_USER, DB_PASSWORD);
            repository.initDatabase();
            emailOffice = new TicketOffice(new EmailNotification(), repository);
            smsOffice = new TicketOffice(new SmsNotification(), repository);

            if (emailOffice.getRegisteredCount() == 0) {
                new TicketDataGenerator(42).fill(emailOffice, DEMO_CUSTOMERS);
                System.out.println("[INIT] База была пуста: добавлено демо-покупателей: " + DEMO_CUSTOMERS);
            }
        } catch (RuntimeException e) {
            // Окно ещё не создано, показать Alert здесь нельзя — запоминаем ошибку для start()
            startupError = e;
        }
    }

    /**
     * Вызывается в потоке интерфейса (JavaFX Application Thread): строим и показываем окно.
     */
    @Override
    public void start(Stage stage) throws IOException {
        Thread.setDefaultUncaughtExceptionHandler((thread, e) ->
                Platform.runLater(() -> showFatal("Непредвиденная ошибка", e)));

        if (startupError != null) {
            showFatal("Не удалось подключиться к базе данных", startupError);
            Platform.exit();
            return;
        }

        URL fxml = getClass().getResource("/view/main_view.fxml");
        FXMLLoader loader = new FXMLLoader(fxml);
        // Контроллер создаём сами и передаём ему сервисы (Dependency Injection),
        // вместо того чтобы FXMLLoader вызывал пустой конструктор
        loader.setControllerFactory(type -> new MainController(emailOffice, smsOffice));
        Parent root = loader.load();

        Scene scene = new Scene(root, 1360, 780);
        scene.getStylesheets().add(getClass().getResource("/view/styles.css").toExternalForm());
        stage.setTitle("Pickme-cash");
        stage.setMinWidth(1100);
        stage.setMinHeight(640);
        stage.setScene(scene);
        stage.show();
    }

    /**
     * Вызывается при закрытии окна. Соединения с БД закрываются после каждого запроса
     * (try-with-resources), поэтому здесь освобождать нечего — только сообщение в консоль.
     */
    @Override
    public void stop() {
        System.out.println("[STOP] Окно закрыто. Данные сохранены в ./data/ticketoffice_db.mv.db");
    }

    private void showFatal(String header, Throwable e) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Pickme-cash");
        alert.setHeaderText(header);
        alert.setContentText(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
        alert.showAndWait();
    }
}
