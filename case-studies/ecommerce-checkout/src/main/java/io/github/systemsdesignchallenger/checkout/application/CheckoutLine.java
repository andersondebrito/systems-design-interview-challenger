package io.github.systemsdesignchallenger.checkout.application;

import io.github.systemsdesignchallenger.checkout.domain.Money;
import io.github.systemsdesignchallenger.checkout.domain.Quantity;
import io.github.systemsdesignchallenger.checkout.domain.Sku;

public record CheckoutLine(int lineNo, Sku sku, Quantity quantity, Money unitPrice, Money lineTotal) {}
