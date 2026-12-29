package io.github.systemsdesignchallenger.checkout.application;

import io.github.systemsdesignchallenger.checkout.domain.Money;
import io.github.systemsdesignchallenger.checkout.domain.Sku;

public record CatalogItem(Sku sku, String title, Money unitPrice) {}
