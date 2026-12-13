-- 教研平台 H2 幂等建表脚本（预览环境，启动时自动执行）
CREATE TABLE IF NOT EXISTS t_research_admin (
    id VARCHAR(32) NOT NULL,
    username VARCHAR(64) NOT NULL,
    password VARCHAR(100) NOT NULL,
    name VARCHAR(64),
    role VARCHAR(32) NOT NULL DEFAULT 'ADMIN',
    status TINYINT NOT NULL DEFAULT 1,
    create_at DATETIME,
    create_by VARCHAR(32),
    update_at DATETIME,
    update_by VARCHAR(32),
    is_deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_research_admin_username ON t_research_admin (username);

CREATE TABLE IF NOT EXISTS t_research_plan (
    id VARCHAR(32) NOT NULL,
    semester VARCHAR(32) NOT NULL,
    subject VARCHAR(32) NOT NULL,
    grade VARCHAR(32) NOT NULL,
    class_type VARCHAR(32) NOT NULL,
    title VARCHAR(200) NOT NULL,
    owner_name VARCHAR(64),
    goal VARCHAR(2000),
    outline VARCHAR(4000),
    class_hours INT NOT NULL DEFAULT 0,
    status VARCHAR(16) NOT NULL DEFAULT 'DRAFT',
    published_key VARCHAR(8),
    review_remark VARCHAR(500),
    submit_by VARCHAR(32),
    submit_at DATETIME,
    approve_by VARCHAR(32),
    approve_at DATETIME,
    create_at DATETIME,
    create_by VARCHAR(32),
    update_at DATETIME,
    update_by VARCHAR(32),
    is_deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_research_plan_published UNIQUE (semester, subject, grade, class_type, published_key)
);
CREATE INDEX IF NOT EXISTS idx_research_plan_owner ON t_research_plan (create_by);
CREATE INDEX IF NOT EXISTS idx_research_plan_status ON t_research_plan (status);

CREATE TABLE IF NOT EXISTS t_research_flow_log (
    id VARCHAR(32) NOT NULL,
    biz_type VARCHAR(32) NOT NULL,
    biz_id VARCHAR(32) NOT NULL,
    action VARCHAR(32) NOT NULL,
    from_status VARCHAR(16),
    to_status VARCHAR(16),
    remark VARCHAR(500),
    operator_id VARCHAR(32),
    operator_name VARCHAR(64),
    create_at DATETIME,
    create_by VARCHAR(32),
    update_at DATETIME,
    update_by VARCHAR(32),
    is_deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_research_flow_biz ON t_research_flow_log (biz_type, biz_id);

CREATE TABLE IF NOT EXISTS t_research_lesson (
    id VARCHAR(32) NOT NULL,
    plan_id VARCHAR(32) NOT NULL,
    seq INT NOT NULL DEFAULT 1,
    title VARCHAR(200) NOT NULL,
    total_goal VARCHAR(2000),
    subject_ref VARCHAR(255),
    board_outline VARCHAR(4000),
    attachments TEXT,
    homework TEXT,
    status VARCHAR(16) NOT NULL DEFAULT 'DRAFT',
    review_remark VARCHAR(500),
    submit_by VARCHAR(32),
    submit_at DATETIME,
    approve_by VARCHAR(32),
    approve_at DATETIME,
    create_at DATETIME,
    create_by VARCHAR(32),
    update_at DATETIME,
    update_by VARCHAR(32),
    is_deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_research_lesson_plan ON t_research_lesson (plan_id, seq);

CREATE TABLE IF NOT EXISTS t_research_lesson_knowledge (
    id VARCHAR(32) NOT NULL,
    lesson_id VARCHAR(32) NOT NULL,
    chapter_id VARCHAR(64),
    chapter_name VARCHAR(200),
    section_id VARCHAR(64),
    section_name VARCHAR(200),
    knowledge_point_id VARCHAR(64),
    knowledge_point_name VARCHAR(200),
    subject_name VARCHAR(64),
    sort_no INT NOT NULL DEFAULT 1,
    create_at DATETIME,
    create_by VARCHAR(32),
    update_at DATETIME,
    update_by VARCHAR(32),
    is_deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_research_lesson_knowledge ON t_research_lesson_knowledge (lesson_id, sort_no);

CREATE TABLE IF NOT EXISTS t_research_lesson_card (
    id VARCHAR(32) NOT NULL,
    lesson_id VARCHAR(32) NOT NULL,
    sort_no INT NOT NULL DEFAULT 1,
    name VARCHAR(200) NOT NULL,
    minutes INT NOT NULL DEFAULT 0,
    pre_assess VARCHAR(2000),
    objectives VARCHAR(2000),
    question_types VARCHAR(2000),
    strategies TEXT,
    examples TEXT,
    exercises TEXT,
    card_homework TEXT,
    completed TINYINT NOT NULL DEFAULT 0,
    create_at DATETIME,
    create_by VARCHAR(32),
    update_at DATETIME,
    update_by VARCHAR(32),
    is_deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_research_card_lesson ON t_research_lesson_card (lesson_id, sort_no);

CREATE TABLE IF NOT EXISTS t_research_exam_paper (
    id VARCHAR(32) NOT NULL,
    name VARCHAR(200) NOT NULL,
    district VARCHAR(100),
    school VARCHAR(100),
    semester VARCHAR(32),
    grade VARCHAR(32),
    subject VARCHAR(32),
    exam_type VARCHAR(32),
    total_score DECIMAL(6,1) NOT NULL DEFAULT 0,
    pdf_url VARCHAR(500),
    status VARCHAR(16) NOT NULL DEFAULT 'DRAFT',
    plan_id VARCHAR(32),
    reject_reason VARCHAR(500),
    owner_name VARCHAR(64),
    submit_by VARCHAR(32),
    submit_at DATETIME,
    approve_by VARCHAR(32),
    approve_at DATETIME,
    create_at DATETIME,
    create_by VARCHAR(32),
    update_at DATETIME,
    update_by VARCHAR(32),
    is_deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_research_exam_paper_filter ON t_research_exam_paper (semester, grade, subject, status);

CREATE TABLE IF NOT EXISTS t_research_exam_question (
    id VARCHAR(32) NOT NULL,
    paper_id VARCHAR(32) NOT NULL,
    no VARCHAR(20) NOT NULL,
    type VARCHAR(32),
    score DECIMAL(5,1) NOT NULL DEFAULT 0,
    difficulty VARCHAR(16),
    stem TEXT,
    answer TEXT,
    analysis TEXT,
    kp_refs TEXT,
    is_key TINYINT NOT NULL DEFAULT 0,
    sort_no INT NOT NULL DEFAULT 1,
    create_at DATETIME,
    create_by VARCHAR(32),
    update_at DATETIME,
    update_by VARCHAR(32),
    is_deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_research_exam_question_paper ON t_research_exam_question (paper_id, sort_no);

CREATE TABLE IF NOT EXISTS t_research_paper (
    id VARCHAR(32) NOT NULL,
    name VARCHAR(200) NOT NULL,
    semester VARCHAR(32),
    grade VARCHAR(32),
    subject VARCHAR(32),
    plan_id VARCHAR(32),
    total_score DECIMAL(6,1) NOT NULL DEFAULT 0,
    duration INT,
    author VARCHAR(64),
    remark VARCHAR(500),
    is_template TINYINT NOT NULL DEFAULT 0,
    template_name VARCHAR(200),
    template_from VARCHAR(32),
    view_type VARCHAR(16),
    owner_name VARCHAR(64),
    create_at DATETIME,
    create_by VARCHAR(32),
    update_at DATETIME,
    update_by VARCHAR(32),
    is_deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_research_paper_filter ON t_research_paper (subject, grade, is_template);
CREATE INDEX IF NOT EXISTS idx_research_paper_owner ON t_research_paper (create_by, is_template);

CREATE TABLE IF NOT EXISTS t_research_paper_question (
    id VARCHAR(32) NOT NULL,
    paper_id VARCHAR(32) NOT NULL,
    sort_no INT NOT NULL DEFAULT 1,
    source_type VARCHAR(16),
    source_id VARCHAR(64),
    score DECIMAL(5,1) NOT NULL DEFAULT 0,
    question_snapshot TEXT,
    create_at DATETIME,
    create_by VARCHAR(32),
    update_at DATETIME,
    update_by VARCHAR(32),
    is_deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_research_paper_question_paper ON t_research_paper_question (paper_id, sort_no);

CREATE TABLE IF NOT EXISTS t_research_resource (
    id VARCHAR(32) NOT NULL,
    name VARCHAR(200) NOT NULL,
    url VARCHAR(500) NOT NULL,
    subject VARCHAR(32),
    grade VARCHAR(32),
    category VARCHAR(32),
    intro VARCHAR(1000),
    kp_refs TEXT,
    owner_name VARCHAR(64),
    create_at DATETIME,
    create_by VARCHAR(32),
    update_at DATETIME,
    update_by VARCHAR(32),
    is_deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_research_resource_filter ON t_research_resource (category, subject, grade);

CREATE TABLE IF NOT EXISTS t_research_lesson_resource (
    id VARCHAR(32) NOT NULL,
    lesson_id VARCHAR(32) NOT NULL,
    resource_id VARCHAR(32) NOT NULL,
    sort_no INT NOT NULL DEFAULT 1,
    create_at DATETIME,
    create_by VARCHAR(32),
    update_at DATETIME,
    update_by VARCHAR(32),
    is_deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_research_lesson_resource ON t_research_lesson_resource (lesson_id, sort_no);

CREATE TABLE IF NOT EXISTS t_research_export_record (
    id VARCHAR(32) NOT NULL,
    export_type VARCHAR(16),
    doc_type VARCHAR(16),
    lesson_ids TEXT,
    file_path VARCHAR(500),
    status VARCHAR(16),
    error_message VARCHAR(500),
    owner_name VARCHAR(64),
    create_at DATETIME,
    create_by VARCHAR(32),
    update_at DATETIME,
    update_by VARCHAR(32),
    is_deleted TINYINT NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_research_export_owner ON t_research_export_record (create_by, doc_type);

-- 内置管理员：admin / 123456（BCrypt），远端不可用时仍可登录
INSERT INTO t_research_admin (id, username, password, name, role, status, create_at, create_by, is_deleted)
SELECT '1', 'admin', '$2a$10$KUohXnxBeIYysDpXDJ2OXeyLasTmoz19wo8fE5qhan82dBkFLk2A2', '教研管理员', 'ADMIN', 1, CURRENT_TIMESTAMP, 'system', 0
FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM t_research_admin WHERE username = 'admin');
