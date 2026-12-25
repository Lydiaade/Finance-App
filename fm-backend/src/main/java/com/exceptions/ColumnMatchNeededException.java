package com.exceptions;

import com.dto.response.FileLayoutResponse;

// The file's layout isn't one this account has a match for yet.
public class ColumnMatchNeededException extends Exception {

    private final FileLayoutResponse layout;

    public ColumnMatchNeededException(FileLayoutResponse layout) {
        super("Match this file's columns before importing it.");
        this.layout = layout;
    }

    public FileLayoutResponse getLayout() {
        return layout;
    }
}
