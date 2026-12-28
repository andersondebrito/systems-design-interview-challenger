package io.github.systemsdesignchallenger.search.adapters.in.schedule;

import io.github.systemsdesignchallenger.search.application.ProductIndex;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class SearchIndexBootstrap {
  private static final Logger log = LoggerFactory.getLogger(SearchIndexBootstrap.class);

  private final ProductIndex index;

  public SearchIndexBootstrap(ProductIndex index) {
    this.index = index;
  }

  @PostConstruct
  void ensureAlias() {
    try {
      index.ensureAlias();
    } catch (RuntimeException ex) {
      log.warn("Search alias was not created at startup");
    }
  }
}
