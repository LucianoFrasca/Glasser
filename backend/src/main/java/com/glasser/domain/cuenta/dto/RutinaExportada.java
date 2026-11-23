package com.glasser.domain.cuenta.dto;

import java.time.Instant;
import java.util.List;

/** La rutina del alumno con todas sus versiones, la más antigua primero. */
public record RutinaExportada(Instant creadoEn, List<VersionRutinaExportada> versiones) {
}
