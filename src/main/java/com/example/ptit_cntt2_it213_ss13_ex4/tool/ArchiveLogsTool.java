package com.example.ptit_cntt2_it213_ss13_ex4.tool;

import com.example.ptit_cntt2_it213_ss13_ex4.dto.ArchiveRequest;
import com.example.ptit_cntt2_it213_ss13_ex4.dto.ArchiveResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Description;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@Slf4j
@Component("archiveOldLogsTool")
@Description("Compresses .log files in a given directory into a .zip archive under C:/data/logistics/archives/ and purges original log files.")
public class ArchiveLogsTool implements Function<ArchiveRequest, ArchiveResponse> {

    private static final String DEFAULT_ARCHIVE_DIR = "C:/data/logistics/archives/";

    @Override
    public ArchiveResponse apply(ArchiveRequest request) {
        log.info("[ArchiveLogsTool] Processing log directory: {}, archiveZipName: {}",
                request.logDirectoryPath(), request.archiveZipName());

        if (request.logDirectoryPath() == null || request.logDirectoryPath().trim().isEmpty()) {
            return ArchiveResponse.failure("Directory path cannot be empty");
        }

        String zipName = request.archiveZipName();
        if (zipName == null || zipName.trim().isEmpty()) {
            zipName = "logs_archive_" + System.currentTimeMillis() + ".zip";
        }
        if (!zipName.endsWith(".zip")) {
            zipName += ".zip";
        }

        try {
            Path sourceDirPath = Paths.get(request.logDirectoryPath()).toAbsolutePath().normalize();
            File sourceDir = sourceDirPath.toFile();

            if (!sourceDir.exists() || !sourceDir.isDirectory()) {
                return ArchiveResponse.failure("Directory does not exist: " + sourceDirPath);
            }

            File[] logFiles = sourceDir.listFiles((dir, name) -> name.toLowerCase().endsWith(".log"));
            if (logFiles == null || logFiles.length == 0) {
                return ArchiveResponse.success("No files to archive", 0, 0L);
            }

            Path archiveDirPath = Paths.get(DEFAULT_ARCHIVE_DIR).toAbsolutePath().normalize();
            if (!Files.exists(archiveDirPath)) {
                Files.createDirectories(archiveDirPath);
            }

            Path zipFilePath = archiveDirPath.resolve(zipName);
            File zipFile = zipFilePath.toFile();

            long totalFreedBytes = 0;
            int archivedCount = 0;
            List<File> filesToDelete = new ArrayList<>();

            try (FileOutputStream fos = new FileOutputStream(zipFile);
                 ZipOutputStream zos = new ZipOutputStream(fos)) {

                for (File logFile : logFiles) {
                    long fileSize = logFile.length();
                    ZipEntry zipEntry = new ZipEntry(logFile.getName());
                    zos.putNextEntry(zipEntry);

                    try (FileInputStream fis = new FileInputStream(logFile)) {
                        byte[] buffer = new byte[8192];
                        int length;
                        while ((length = fis.read(buffer)) >= 0) {
                            zos.write(buffer, 0, length);
                        }
                    }
                    zos.closeEntry();

                    totalFreedBytes += fileSize;
                    archivedCount++;
                    filesToDelete.add(logFile);
                }
            }

            for (File file : filesToDelete) {
                file.delete();
            }

            String normalizedZipPath = zipFilePath.toString().replace('\\', '/');
            return ArchiveResponse.success(normalizedZipPath, archivedCount, totalFreedBytes);

        } catch (IOException ex) {
            log.error("[ArchiveLogsTool] Error during log archiving: {}", ex.getMessage(), ex);
            return ArchiveResponse.failure("IO Exception during archiving: " + ex.getMessage());
        }
    }
}
