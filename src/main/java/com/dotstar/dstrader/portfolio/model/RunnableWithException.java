package com.dotstar.dstrader.portfolio.model;

import com.dotstar.dstrader.portfolio.exceptions.RunnableException;

public interface RunnableWithException {
    void runEx() throws RunnableException;
}
