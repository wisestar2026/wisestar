package cn.wisestar.research.export.dto;

import java.time.LocalDateTime;
import java.util.List;

import cn.wisestar.research.export.ResearchExportRecord;

public record ExportView(String id, String exportType, String docType, List<String> lessonIds, String status,
		String errorMessage, String ownerName, LocalDateTime createAt) {

	public static ExportView of(ResearchExportRecord record, List<String> lessonIds) {
		return new ExportView(record.getId(), record.getExportType(), record.getDocType(), lessonIds,
				record.getStatus(), record.getErrorMessage(), record.getOwnerName(), record.getCreateAt());
	}

}
