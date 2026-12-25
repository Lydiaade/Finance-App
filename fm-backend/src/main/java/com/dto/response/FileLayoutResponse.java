package com.dto.response;

import com.dto.ColumnMatch;

import java.util.List;
import java.util.Map;

// A file's columns with the first row's values as examples, and the match to start from: the
// account's saved one where its columns are in the file, otherwise a guess from the column names.
public record FileLayoutResponse(
        List<String> columns,
        Map<String, String> examples,
        ColumnMatch suggestedMatch,
        boolean savedMatchFits
) {
}
