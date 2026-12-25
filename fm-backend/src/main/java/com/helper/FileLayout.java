package com.helper;

import java.util.List;
import java.util.Map;

public record FileLayout(List<String> columns, Map<String, String> examples) {
}
