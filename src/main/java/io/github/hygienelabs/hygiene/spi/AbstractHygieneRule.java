package io.github.hygienelabs.hygiene.spi;

import io.github.hygienelabs.hygiene.validator.ValidationScope;

public abstract class AbstractHygieneRule implements HygieneRule {

    @Override
    public ValidationScope scope() {
        return ValidationScope.PER_MODULE;
    }
}
