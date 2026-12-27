package cz.kso.fabric.numismatics.services.imports;

import cz.kso.fabric.numismatics.api.model.CoinDTO;
import cz.kso.fabric.numismatics.api.model.ManifestFileDTO;
import cz.kso.fabric.numismatics.api.model.PeriodDTO;
import cz.kso.fabric.numismatics.api.model.RulerDTO;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public record ValidatedBackup(List<PeriodDTO> periods,
                              List<RulerDTO> rulers,
                              List<CoinDTO> coins,
                              Map<UUID, BackupFile> files,
                              long coinCount,
                              List<String> warnings) {

    public record BackupFile(ManifestFileDTO metadata, ZipArchiveEntry entry) {
    }
}
