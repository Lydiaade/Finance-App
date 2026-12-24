package com.helper;

import com.dto.Transaction;
import com.dto.response.SkippedRowResponse;

import java.util.List;

public record CsvParseResult(List<ParsedRow> rows, List<SkippedRowResponse> skippedRows) {

    public record ParsedRow(int rowNumber, Transaction transaction) {
    }
}
