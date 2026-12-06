package cn.wisestar.research.exam;

public final class ExamStatus {

	public static final String DRAFT = "DRAFT";

	public static final String PENDING = "PENDING";

	public static final String ARCHIVED = "ARCHIVED";

	private ExamStatus() {
	}

	public static String name(String status) {
		if (PENDING.equals(status)) {
			return "待审核";
		}
		if (ARCHIVED.equals(status)) {
			return "已归档";
		}
		return "草稿";
	}

}
