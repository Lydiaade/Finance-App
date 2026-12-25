package com.repository;

import com.dto.FileUpload;
import com.dto.response.FileInfoResponse;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface FileUploadRepository extends JpaRepository<FileUpload, Long> {
    @Query("SELECT new com.dto.response.FileInfoResponse(f.id, f.fileName, f.successfulTransactions, f.failedTransactions, f.uploadedAt, f.bankAccount) FROM FileUpload f")
    List<FileInfoResponse> getUploadCondensedData();

    List<FileUpload> findAllByBankAccount_Id(int accountId);

    boolean existsByBankAccount_Id(int accountId);

    @Query("SELECT MAX(f.uploadedAt) FROM FileUpload f")
    Optional<LocalDateTime> findLatestUploadedAt();

    // Each account's id with when a file was last imported into it.
    @Query("SELECT f.bankAccount.id, MAX(f.uploadedAt) FROM FileUpload f GROUP BY f.bankAccount.id")
    List<Object[]> findLastImportPerAccount();
}
