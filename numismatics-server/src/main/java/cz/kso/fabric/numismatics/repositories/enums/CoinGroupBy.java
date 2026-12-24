package cz.kso.fabric.numismatics.repositories.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum CoinGroupBy {

    METAL("metal"),
    MINT("mint");

    private final String property;
}
