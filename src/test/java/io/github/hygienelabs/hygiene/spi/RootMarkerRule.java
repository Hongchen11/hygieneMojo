package io.github.hygienelabs.hygiene.spi;

import io.github.hygienelabs.hygiene.validator.ValidationScope;

public class RootMarkerRule extends MarkerRule {

    @Override
    public ValidationScope scope() {
        return ValidationScope.ROOT_ONLY;
    }
}
