/**
 * Klient desktopowy JavaDemy: interfejs JavaFX, lokalna baza SQLite, treści kursu,
 * wykonywanie kodu ucznia i analiza błędów.
 */
module pl.javademy.client {
    requires javafx.controls;
    requires javafx.fxml;
    requires javafx.media;
    requires com.google.gson;
    requires java.compiler;
    requires java.sql;
    requires org.xerial.sqlitejdbc;

    opens pl.javademy.client.app to javafx.fxml;
    opens pl.javademy.client.model to com.google.gson;
    opens pl.javademy.client.auth to com.google.gson;
    opens pl.javademy.client.analysis to com.google.gson;

    exports pl.javademy.client.app;
    exports pl.javademy.client.ui;
    exports pl.javademy.client.model;
    exports pl.javademy.client.auth;
    exports pl.javademy.client.storage;
    exports pl.javademy.client.engine;
    exports pl.javademy.client.analysis;
}
