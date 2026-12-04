package com.chattingo.config;

import io.github.cdimascio.dotenv.Dotenv;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import javax.sql.DataSource;

@Configuration
public class DataSourceConfig {

    @Bean
    @Primary
    public DataSource dataSource() {

        Dotenv dotenv = Dotenv.configure()
                .directory(".")
                .ignoreIfMissing()
                .load();

        String url = getConfig(
                "SPRING_DATASOURCE_URL",
                dotenv,
                "jdbc:mysql://localhost:3306/chattingo_db?createDatabaseIfNotExist=true"
        );

        String username = getConfig(
                "SPRING_DATASOURCE_USERNAME",
                dotenv,
                "admin"
        );

        String password = getConfig(
                "SPRING_DATASOURCE_PASSWORD",
                dotenv,
                "admin123"
        );

        return DataSourceBuilder.create()
                .url(url)
                .username(username)
                .password(password)
                .driverClassName("com.mysql.cj.jdbc.Driver")
                .build();
    }

    private String getConfig(String key, Dotenv dotenv, String defaultValue) {

        String envValue = System.getenv(key);

        if (envValue != null && !envValue.isBlank()) {
            return envValue;
        }

        return dotenv.get(key, defaultValue);
    }
}
