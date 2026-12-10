package org.ticket.office;

import javafx.application.Application;

/**
 * Точка входа для исполняемого JAR.
 * Если главный класс JAR сам наследует Application, Java без модульного пути
 * отказывается его запускать («JavaFX runtime components are missing»).
 * Обычный класс-посредник обходит эту проверку и просто запускает приложение.
 */
public final class Launcher {

    private Launcher() {
    }

    public static void main(String[] args) {
        Application.launch(TicketOfficeApp.class, args);
    }
}
