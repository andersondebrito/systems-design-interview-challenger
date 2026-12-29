package io.github.systemsdesignchallenger.mcp;

import org.springframework.boot.Banner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class McpApplication {
  public static void main(String[] args) {
    SpringApplication application = new SpringApplication(McpApplication.class);
    if ("stdio".equalsIgnoreCase(System.getenv().getOrDefault("MCP_MODE", "http"))) {
      application.setWebApplicationType(WebApplicationType.NONE);
      application.setBannerMode(Banner.Mode.OFF);
    }
    application.run(args);
  }
}
