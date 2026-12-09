package com.example.cesop;

import java.awt.Desktop;
import java.net.URI;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;

@SpringBootApplication
public class CesopApplication {
    public static void main(String[] args) {
        SpringApplication.run(CesopApplication.class, args);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void openBrowser() {
        String url = "http://localhost:8080/";
        try {
            if (Desktop.isDesktopSupported()) Desktop.getDesktop().browse(URI.create(url));
            else System.out.println("Open " + url + " in your browser.");
        } catch (Exception ex) {
            System.out.println("Open " + url + " in your browser.");
        }
    }
}
