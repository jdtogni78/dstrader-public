package com.dotstar.dstrader;

import lombok.extern.log4j.Log4j2;

import java.util.HashSet;
import java.util.Set;

public interface OptionsListener {
    void securityDefinitionOptionalParameter(int reqId, String exchange, int underlyingConId, String tradingClass, String multiplier, Set<String> expirations, Set<Double> strikes);
    void securityDefinitionOptionalParameterEnd(int reqId);
}
