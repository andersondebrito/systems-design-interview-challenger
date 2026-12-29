package io.github.systemsdesignchallenger.vectors;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class VectorDatabasesApplication {
  public static void main(String[] args) {
    SpringApplication.run(VectorDatabasesApplication.class, args);
  }
}
