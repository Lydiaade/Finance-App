package com.exceptions;

public class InvalidCsvFileException extends Exception {
    public InvalidCsvFileException(String errorMessage) {
        super(errorMessage);
    }
}
