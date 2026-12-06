package cn.wisestar.research.export;

import com.baomidou.mybatisplus.annotation.TableName;

import cn.wisestar.research.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@TableName("t_research_export_record")
@EqualsAndHashCode(callSuper = false)
public class ResearchExportRecord extends BaseEntity {

	private String exportType;

	private String docType;

	private String lessonIds;

	private String filePath;

	private String status;

	private String errorMessage;

	private String ownerName;

}
