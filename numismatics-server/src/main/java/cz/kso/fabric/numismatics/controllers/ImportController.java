package cz.kso.fabric.numismatics.controllers;

import cz.kso.fabric.numismatics.api.ImportApi;
import cz.kso.fabric.numismatics.api.model.CollectionBackupDTO;
import cz.kso.fabric.numismatics.api.model.ImportReportDTO;
import cz.kso.fabric.numismatics.services.ImportService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ImportController implements ImportApi {

    private final ImportService importService;

    public ImportController(ImportService importService) {
        this.importService = importService;
    }

    @Override
    public ResponseEntity<ImportReportDTO> importCollection(CollectionBackupDTO collectionBackupDTO, Boolean dryRun) {
        return ResponseEntity.ok(importService.importCollection(collectionBackupDTO, dryRun));
    }
}
