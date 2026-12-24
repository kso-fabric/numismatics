package cz.kso.fabric.numismatics.services.imports;

import cz.kso.fabric.numismatics.api.model.BackupImageDTO;
import cz.kso.fabric.numismatics.api.model.CoinDTO;
import cz.kso.fabric.numismatics.api.model.PeriodDTO;
import cz.kso.fabric.numismatics.api.model.RulerDTO;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public record ValidatedBackup(List<PeriodDTO> periods,
                              List<RulerDTO> rulers,
                              List<CoinDTO> coins,
                              Map<UUID, BackupImageDTO> images,
                              long coinCount) {
}
