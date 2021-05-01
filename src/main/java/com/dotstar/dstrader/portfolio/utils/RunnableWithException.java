package com.dotstar.dstrader.portfolio.utils;

import com.dotstar.dstrader.portfolio.exceptions.RunnableException;

public interface RunnableWithException {
    void runEx() throws RunnableException;
}
