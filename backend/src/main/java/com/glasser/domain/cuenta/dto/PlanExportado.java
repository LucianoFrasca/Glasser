package com.glasser.domain.cuenta.dto;

import java.time.Instant;
import java.util.List;

/** El plan de alimentación del alumno con todas sus versiones, la más antigua primero. */
public record PlanExportado(Instant creadoEn, List<VersionPlanExportada> versiones) {
}
