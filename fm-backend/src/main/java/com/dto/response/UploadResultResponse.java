package com.dto.response;

import java.util.List;

public record UploadResultResponse(FileInfoResponse upload, List<DuplicateRowResponse> duplicates, List<SkippedRowResponse> skippedRows) {
}
