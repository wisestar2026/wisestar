-- H2 2.1.214; 
;              
CREATE USER IF NOT EXISTS "SA" SALT 'fd95bf6b4c85f734' HASH '6571237ca3d772418be093edc5bbff5ac641b73d5fbd51da4360add5915c0421' ADMIN;          
DROP TABLE IF EXISTS "public"."t_research_admin" CASCADE;      
DROP TABLE IF EXISTS "public"."t_research_plan" CASCADE;       
DROP TABLE IF EXISTS "public"."t_research_flow_log" CASCADE;   
DROP TABLE IF EXISTS "public"."t_research_lesson" CASCADE;     
DROP TABLE IF EXISTS "public"."t_research_lesson_card" CASCADE;
DROP TABLE IF EXISTS "public"."t_research_exam_paper" CASCADE; 
DROP TABLE IF EXISTS "public"."t_research_exam_question" CASCADE;              
DROP TABLE IF EXISTS "public"."t_research_paper" CASCADE;      
DROP TABLE IF EXISTS "public"."t_research_paper_question" CASCADE;             
DROP TABLE IF EXISTS "public"."t_research_resource" CASCADE;   
DROP TABLE IF EXISTS "public"."t_research_lesson_resource" CASCADE;            
DROP TABLE IF EXISTS "public"."t_research_export_record" CASCADE;              
CREATE CACHED TABLE "public"."t_research_admin"(
    "id" CHARACTER VARYING(32) NOT NULL,
    "username" CHARACTER VARYING(64) NOT NULL,
    "password" CHARACTER VARYING(100) NOT NULL,
    "name" CHARACTER VARYING(64),
    "role" CHARACTER VARYING(32) DEFAULT 'ADMIN' NOT NULL,
    "status" TINYINT DEFAULT 1 NOT NULL,
    "create_at" TIMESTAMP,
    "create_by" CHARACTER VARYING(32),
    "update_at" TIMESTAMP,
    "update_by" CHARACTER VARYING(32),
    "is_deleted" TINYINT DEFAULT 0 NOT NULL
);              
ALTER TABLE "public"."t_research_admin" ADD CONSTRAINT "public"."CONSTRAINT_5" PRIMARY KEY("id");              
-- 1 +/- SELECT COUNT(*) FROM public.t_research_admin;         
INSERT INTO "public"."t_research_admin" VALUES
('1', 'admin', '$2a$10$KUohXnxBeIYysDpXDJ2OXeyLasTmoz19wo8fE5qhan82dBkFLk2A2', U&'\6559\7814\7ba1\7406\5458', 'ADMIN', 1, TIMESTAMP '2026-11-23 12:47:21.011005', 'system', NULL, NULL, 0);     
CREATE UNIQUE INDEX "public"."uk_research_admin_username" ON "public"."t_research_admin"("username" NULLS FIRST);              
CREATE CACHED TABLE "public"."t_research_plan"(
    "id" CHARACTER VARYING(32) NOT NULL,
    "semester" CHARACTER VARYING(32) NOT NULL,
    "subject" CHARACTER VARYING(32) NOT NULL,
    "grade" CHARACTER VARYING(32) NOT NULL,
    "class_type" CHARACTER VARYING(32) NOT NULL,
    "title" CHARACTER VARYING(200) NOT NULL,
    "owner_name" CHARACTER VARYING(64),
    "goal" CHARACTER VARYING(2000),
    "outline" CHARACTER VARYING(4000),
    "class_hours" INTEGER DEFAULT 0 NOT NULL,
    "status" CHARACTER VARYING(16) DEFAULT 'DRAFT' NOT NULL,
    "published_key" CHARACTER VARYING(8),
    "review_remark" CHARACTER VARYING(500),
    "submit_by" CHARACTER VARYING(32),
    "submit_at" TIMESTAMP,
    "approve_by" CHARACTER VARYING(32),
    "approve_at" TIMESTAMP,
    "create_at" TIMESTAMP,
    "create_by" CHARACTER VARYING(32),
    "update_at" TIMESTAMP,
    "update_by" CHARACTER VARYING(32),
    "is_deleted" TINYINT DEFAULT 0 NOT NULL
);   
ALTER TABLE "public"."t_research_plan" ADD CONSTRAINT "public"."CONSTRAINT_A" PRIMARY KEY("id");               
-- 4 +/- SELECT COUNT(*) FROM public.t_research_plan;          
INSERT INTO "public"."t_research_plan" VALUES
('2124848013040955394', '2026-2027-1', U&'\6570\5b66', U&'\4e03\5e74\7ea7', U&'\540c\6b65\73ed', U&'\4e03\5e74\7ea7\6570\5b66\79cb\5b63\540c\6b65\73ed\65b9\6848', U&'\6559\7814\7ba1\7406\5458', U&'\592f\5b9e\57fa\7840\ff0c\8986\76d6\6709\7406\6570\5230\4e00\5143\4e00\6b21\65b9\7a0b', U&'1-4\5468 \6709\7406\6570\ff1b5-8\5468 \6574\5f0f\ff1b9-12\5468 \65b9\7a0b\ff1b13-16\5468 \7efc\5408\6d4b\8bc4', 16, 'APPROVED', '1', '', U&'\6559\7814\7ba1\7406\5458', TIMESTAMP '2026-12-10 08:09:05.85888', U&'\6559\7814\7ba1\7406\5458', TIMESTAMP '2026-12-10 08:09:08.073978', TIMESTAMP '2026-11-23 12:50:18.734856', '1', TIMESTAMP '2026-11-23 12:50:18.734856', '1', 0),
('2124848267127697409', '2026-2027-1', U&'\6570\5b66', U&'\4e03\5e74\7ea7', U&'\540c\6b65\73ed', U&'\91cd\590d\7ec4\5408\65b9\6848', U&'\6559\7814\7ba1\7406\5458', NULL, NULL, 12, 'PENDING', NULL, NULL, U&'\6559\7814\7ba1\7406\5458', TIMESTAMP '2026-11-23 12:51:19.348913', NULL, NULL, TIMESTAMP '2026-11-23 12:51:19.312783', '1', TIMESTAMP '2026-11-23 12:51:19.312783', '1', 0),
('2124854513423626241', '2026-2027-2', U&'\82f1\8bed', U&'\516b\5e74\7ea7', U&'\63d0\9ad8\73ed', U&'\516b\5e74\7ea7\82f1\8bed\6625\5b63\63d0\9ad8\65b9\6848', U&'\4e09\53f0\6821\533a', NULL, NULL, 18, 'APPROVED', '1', U&'\540c\610f', U&'\4e09\53f0\6821\533a', TIMESTAMP '2026-11-23 13:16:08.699051', U&'\6d4b\8bd5\6821\957f(\4e09\53f0)', TIMESTAMP '2026-11-23 13:16:08.769057', TIMESTAMP '2026-11-23 13:16:08.546156', '2109281901901582338', TIMESTAMP '2026-11-23 13:16:08.546156', '2109281901901582338', 0),
('2129172180884275201', U&'2026\6625', U&'\6570\5b66', U&'\4e03\5e74\7ea7', U&'\540c\6b65\73ed', U&'\70df\6d4b\65b9\6848-\8bfe\6b21', U&'\6559\7814\7ba1\7406\5458', U&'\5192\70df\6d4b\8bd5', U&'\5192\70df', 10, 'DRAFT', '1', 'ok', U&'\6559\7814\7ba1\7406\5458', TIMESTAMP '2026-12-05 11:13:00.751466', U&'\6559\7814\7ba1\7406\5458', TIMESTAMP '2026-12-05 11:13:00.802219', TIMESTAMP '2026-12-05 11:13:00.687861', '1', TIMESTAMP '2026-12-05 11:13:00.687861', '1', 1);    
CREATE INDEX "public"."idx_research_plan_owner" ON "public"."t_research_plan"("create_by" NULLS FIRST);        
CREATE INDEX "public"."idx_research_plan_status" ON "public"."t_research_plan"("status" NULLS FIRST);          
CREATE CACHED TABLE "public"."t_research_flow_log"(
    "id" CHARACTER VARYING(32) NOT NULL,
    "biz_type" CHARACTER VARYING(32) NOT NULL,
    "biz_id" CHARACTER VARYING(32) NOT NULL,
    "action" CHARACTER VARYING(32) NOT NULL,
    "from_status" CHARACTER VARYING(16),
    "to_status" CHARACTER VARYING(16),
    "remark" CHARACTER VARYING(500),
    "operator_id" CHARACTER VARYING(32),
    "operator_name" CHARACTER VARYING(64),
    "create_at" TIMESTAMP,
    "create_by" CHARACTER VARYING(32),
    "update_at" TIMESTAMP,
    "update_by" CHARACTER VARYING(32),
    "is_deleted" TINYINT DEFAULT 0 NOT NULL
);              
ALTER TABLE "public"."t_research_flow_log" ADD CONSTRAINT "public"."CONSTRAINT_A5" PRIMARY KEY("id");          
-- 25 +/- SELECT COUNT(*) FROM public.t_research_flow_log;     
INSERT INTO "public"."t_research_flow_log" VALUES
('2124848013070315522', 'PLAN', '2124848013040955394', 'CREATE', NULL, 'DRAFT', NULL, '1', U&'\6559\7814\7ba1\7406\5458', TIMESTAMP '2026-11-23 12:50:18.741626', '1', TIMESTAMP '2026-11-23 12:50:18.741626', '1', 0),
('2124848266766987265', 'PLAN', '2124848013040955394', 'SUBMIT', 'DRAFT', 'PENDING', NULL, '1', U&'\6559\7814\7ba1\7406\5458', TIMESTAMP '2026-11-23 12:51:19.226835', '1', TIMESTAMP '2026-11-23 12:51:19.226835', '1', 0),
('2124848266951536642', 'PLAN', '2124848013040955394', 'APPROVE', 'PENDING', 'APPROVED', U&'\65b9\6848\5b8c\6574\ff0c\540c\610f\53d1\5e03', '1', U&'\6559\7814\7ba1\7406\5458', TIMESTAMP '2026-11-23 12:51:19.271601', '1', TIMESTAMP '2026-11-23 12:51:19.271601', '1', 0),
('2124848267131891714', 'PLAN', '2124848267127697409', 'CREATE', NULL, 'DRAFT', NULL, '1', U&'\6559\7814\7ba1\7406\5458', TIMESTAMP '2026-11-23 12:51:19.314138', '1', TIMESTAMP '2026-11-23 12:51:19.314138', '1', 0),
('2124848267282886658', 'PLAN', '2124848267127697409', 'SUBMIT', 'DRAFT', 'PENDING', NULL, '1', U&'\6559\7814\7ba1\7406\5458', TIMESTAMP '2026-11-23 12:51:19.350758', '1', TIMESTAMP '2026-11-23 12:51:19.350758', '1', 0),
('2124848267480018945', 'PLAN', '2124848013040955394', 'WITHDRAW', 'APPROVED', 'DRAFT', NULL, '1', U&'\6559\7814\7ba1\7406\5458', TIMESTAMP '2026-11-23 12:51:19.397585', '1', TIMESTAMP '2026-11-23 12:51:19.397585', '1', 0),
('2124854513440403458', 'PLAN', '2124854513423626241', 'CREATE', NULL, 'DRAFT', NULL, '2109281901901582338', U&'\4e09\53f0\6821\533a', TIMESTAMP '2026-11-23 13:16:08.549787', '2109281901901582338', TIMESTAMP '2026-11-23 13:16:08.549787', '2109281901901582338', 0),
('2124854514094714882', 'PLAN', '2124854513423626241', 'SUBMIT', 'DRAFT', 'PENDING', NULL, '2109281901901582338', U&'\4e09\53f0\6821\533a', TIMESTAMP '2026-11-23 13:16:08.705464', '2109281901901582338', TIMESTAMP '2026-11-23 13:16:08.705464', '2109281901901582338', 0),
('2124854514375733250', 'PLAN', '2124854513423626241', 'APPROVE', 'PENDING', 'APPROVED', U&'\540c\610f', '2100552625379442689', U&'\6d4b\8bd5\6821\957f(\4e09\53f0)', TIMESTAMP '2026-11-23 13:16:08.772969', '2100552625379442689', TIMESTAMP '2026-11-23 13:16:08.772969', '2100552625379442689', 0),
('2129172180913635329', 'PLAN', '2129172180884275201', 'CREATE', NULL, 'DRAFT', NULL, '1', U&'\6559\7814\7ba1\7406\5458', TIMESTAMP '2026-12-05 11:13:00.694094', '1', TIMESTAMP '2026-12-05 11:13:00.694094', '1', 0),
('2129172181190459393', 'PLAN', '2129172180884275201', 'SUBMIT', 'DRAFT', 'PENDING', NULL, '1', U&'\6559\7814\7ba1\7406\5458', TIMESTAMP '2026-12-05 11:13:00.760985', '1', TIMESTAMP '2026-12-05 11:13:00.760985', '1', 0),
('2129172181375008770', 'PLAN', '2129172180884275201', 'APPROVE', 'PENDING', 'APPROVED', 'ok', '1', U&'\6559\7814\7ba1\7406\5458', TIMESTAMP '2026-12-05 11:13:00.804049', '1', TIMESTAMP '2026-12-05 11:13:00.804049', '1', 0),
('2129172181609889794', 'LESSON', '2129172181605695490', 'CREATE', NULL, 'DRAFT', NULL, '1', U&'\6559\7814\7ba1\7406\5458', TIMESTAMP '2026-12-05 11:13:00.860032', '1', TIMESTAMP '2026-12-05 11:13:00.860032', '1', 0),
('2129172183270834177', 'LESSON', '2129172181605695490', 'SUBMIT', 'DRAFT', 'PENDING', NULL, '1', U&'\6559\7814\7ba1\7406\5458', TIMESTAMP '2026-12-05 11:13:01.25575', '1', TIMESTAMP '2026-12-05 11:13:01.25575', '1', 0),
('2129172183509909505', 'LESSON', '2129172181605695490', 'APPROVE', 'PENDING', 'FINAL', U&'\5b9a\7a3f', '1', U&'\6559\7814\7ba1\7406\5458', TIMESTAMP '2026-12-05 11:13:01.312541', '1', TIMESTAMP '2026-12-05 11:13:01.312541', '1', 0),
('2129172183639932930', 'LESSON', '2129172181605695490', 'REOPEN', 'FINAL', 'DRAFT', U&'\5b9a\7a3f\540e\4fee\6539\ff0c\9700\91cd\65b0\63d0\4ea4\5ba1\6838', '1', U&'\6559\7814\7ba1\7406\5458', TIMESTAMP '2026-12-05 11:13:01.343853', '1', TIMESTAMP '2026-12-05 11:13:01.343853', '1', 0),
('2129172184004837378', 'LESSON', '2129172181605695490', 'DELETE', 'DRAFT', NULL, NULL, '1', U&'\6559\7814\7ba1\7406\5458', TIMESTAMP '2026-12-05 11:13:01.430566', '1', TIMESTAMP '2026-12-05 11:13:01.430566', '1', 0),
('2129172184097112066', 'PLAN', '2129172180884275201', 'WITHDRAW', 'APPROVED', 'DRAFT', NULL, '1', U&'\6559\7814\7ba1\7406\5458', TIMESTAMP '2026-12-05 11:13:01.452322', '1', TIMESTAMP '2026-12-05 11:13:01.452322', '1', 0);        
INSERT INTO "public"."t_research_flow_log" VALUES
('2129172184151638018', 'PLAN', '2129172180884275201', 'DELETE', 'DRAFT', NULL, NULL, '1', U&'\6559\7814\7ba1\7406\5458', TIMESTAMP '2026-12-05 11:13:01.466034', '1', TIMESTAMP '2026-12-05 11:13:01.466034', '1', 0),
('2129520075596730370', 'LESSON', '2129520075131162626', 'CREATE', NULL, 'DRAFT', NULL, '1', U&'\6559\7814\7ba1\7406\5458', TIMESTAMP '2026-12-06 10:15:25.250235', '1', TIMESTAMP '2026-12-06 10:15:25.250235', '1', 0),
('2130937836831051777', 'PLAN', '2124848013040955394', 'SUBMIT', 'DRAFT', 'PENDING', NULL, '1', U&'\6559\7814\7ba1\7406\5458', TIMESTAMP '2026-12-10 08:09:05.871568', '1', TIMESTAMP '2026-12-10 08:09:05.871568', '1', 0),
('2130937846087880706', 'PLAN', '2124848013040955394', 'APPROVE', 'PENDING', 'APPROVED', '', '1', U&'\6559\7814\7ba1\7406\5458', TIMESTAMP '2026-12-10 08:09:08.075718', '1', TIMESTAMP '2026-12-10 08:09:08.075718', '1', 0),
('2130937894896996353', 'LESSON', '2130937894884413442', 'CREATE', NULL, 'DRAFT', NULL, '1', U&'\6559\7814\7ba1\7406\5458', TIMESTAMP '2026-12-10 08:09:19.713482', '1', TIMESTAMP '2026-12-10 08:09:19.713482', '1', 0),
('2130941538841202689', 'LESSON', '2130937894884413442', 'SUBMIT', 'DRAFT', 'PENDING', NULL, '1', U&'\6559\7814\7ba1\7406\5458', TIMESTAMP '2026-12-10 08:23:48.497833', '1', TIMESTAMP '2026-12-10 08:23:48.497833', '1', 0),
('2130941555060576258', 'LESSON', '2130937894884413442', 'APPROVE', 'PENDING', 'FINAL', '', '1', U&'\6559\7814\7ba1\7406\5458', TIMESTAMP '2026-12-10 08:23:52.364043', '1', TIMESTAMP '2026-12-10 08:23:52.364043', '1', 0);         
CREATE INDEX "public"."idx_research_flow_biz" ON "public"."t_research_flow_log"("biz_type" NULLS FIRST, "biz_id" NULLS FIRST); 
CREATE CACHED TABLE "public"."t_research_lesson"(
    "id" CHARACTER VARYING(32) NOT NULL,
    "plan_id" CHARACTER VARYING(32) NOT NULL,
    "seq" INTEGER DEFAULT 1 NOT NULL,
    "title" CHARACTER VARYING(200) NOT NULL,
    "total_goal" CHARACTER VARYING(2000),
    "subject_ref" CHARACTER VARYING(255),
    "board_outline" CHARACTER VARYING(4000),
    "attachments" CHARACTER VARYING,
    "homework" CHARACTER VARYING,
    "status" CHARACTER VARYING(16) DEFAULT 'DRAFT' NOT NULL,
    "review_remark" CHARACTER VARYING(500),
    "submit_by" CHARACTER VARYING(32),
    "submit_at" TIMESTAMP,
    "approve_by" CHARACTER VARYING(32),
    "approve_at" TIMESTAMP,
    "create_at" TIMESTAMP,
    "create_by" CHARACTER VARYING(32),
    "update_at" TIMESTAMP,
    "update_by" CHARACTER VARYING(32),
    "is_deleted" TINYINT DEFAULT 0 NOT NULL
);          
ALTER TABLE "public"."t_research_lesson" ADD CONSTRAINT "public"."CONSTRAINT_AD" PRIMARY KEY("id");            
-- 3 +/- SELECT COUNT(*) FROM public.t_research_lesson;        
INSERT INTO "public"."t_research_lesson" VALUES
('2129172181605695490', '2129172180884275201', 1, U&'\7b2c1\8bb2 \5192\70df', U&'\76ee\6807', U&'\4eba\6559\4e03\4e0a \7b2c\4e00\7ae0', U&'\677f\4e66', U&'\94fe\63a5', U&'\4f5c\4e1a', 'DRAFT', U&'\5b9a\7a3f', U&'\6559\7814\7ba1\7406\5458', TIMESTAMP '2026-12-05 11:13:01.251479', U&'\6559\7814\7ba1\7406\5458', TIMESTAMP '2026-12-05 11:13:01.306673', TIMESTAMP '2026-12-05 11:13:00.85894', '1', TIMESTAMP '2026-12-05 11:13:00.85894', '1', 1),
('2129520075131162626', '2124854513423626241', 1, '1', NULL, NULL, NULL, NULL, NULL, 'DRAFT', NULL, NULL, NULL, NULL, NULL, TIMESTAMP '2026-12-06 10:15:25.141672', '1', TIMESTAMP '2026-12-06 10:15:25.141672', '1', 0),
('2130937894884413442', '2124848013040955394', 1, '1111', NULL, NULL, NULL, NULL, NULL, 'FINAL', '', U&'\6559\7814\7ba1\7406\5458', TIMESTAMP '2026-12-10 08:23:48.4929', U&'\6559\7814\7ba1\7406\5458', TIMESTAMP '2026-12-10 08:23:52.361888', TIMESTAMP '2026-12-10 08:09:19.711162', '1', TIMESTAMP '2026-12-10 08:09:19.711162', '1', 0);            
CREATE INDEX "public"."idx_research_lesson_plan" ON "public"."t_research_lesson"("plan_id" NULLS FIRST, "seq" NULLS FIRST);    
CREATE CACHED TABLE "public"."t_research_lesson_card"(
    "id" CHARACTER VARYING(32) NOT NULL,
    "lesson_id" CHARACTER VARYING(32) NOT NULL,
    "sort_no" INTEGER DEFAULT 1 NOT NULL,
    "name" CHARACTER VARYING(200) NOT NULL,
    "minutes" INTEGER DEFAULT 0 NOT NULL,
    "pre_assess" CHARACTER VARYING(2000),
    "objectives" CHARACTER VARYING(2000),
    "question_types" CHARACTER VARYING(2000),
    "strategies" CHARACTER VARYING,
    "examples" CHARACTER VARYING,
    "exercises" CHARACTER VARYING,
    "card_homework" CHARACTER VARYING,
    "completed" TINYINT DEFAULT 0 NOT NULL,
    "create_at" TIMESTAMP,
    "create_by" CHARACTER VARYING(32),
    "update_at" TIMESTAMP,
    "update_by" CHARACTER VARYING(32),
    "is_deleted" TINYINT DEFAULT 0 NOT NULL
);               
ALTER TABLE "public"."t_research_lesson_card" ADD CONSTRAINT "public"."CONSTRAINT_C" PRIMARY KEY("id");        
-- 4 +/- SELECT COUNT(*) FROM public.t_research_lesson_card;   
INSERT INTO "public"."t_research_lesson_card" VALUES
('2129172182033514497', '2129172181605695490', 1, U&'\6982\5ff5\6539', 12, U&'\5b66\60c5', U&'\76ee\6807', U&'\8fa8\6790', U&'\8bb2\6388', NULL, NULL, NULL, 1, TIMESTAMP '2026-12-05 11:13:00.961027', '1', TIMESTAMP '2026-12-05 11:13:00.961027', '1', 0),
('2129172182553608194', '2129172181605695490', 1, U&'\7ec3\4e60', 15, 'x', 'y', 'z', 'w', NULL, NULL, NULL, 1, TIMESTAMP '2026-12-05 11:13:01.084672', '1', TIMESTAMP '2026-12-05 11:13:01.084672', '1', 1),
('2130937990514544641', '2130937894884413442', 1, '11', 20, '11', '11', '11', '11', NULL, NULL, NULL, 1, TIMESTAMP '2026-12-10 08:09:42.510547', '1', TIMESTAMP '2026-12-10 08:09:42.510547', '1', 0),
('2130938025193050114', '2130937894884413442', 2, '22', 20, '22', '22', '22', '22', NULL, NULL, NULL, 1, TIMESTAMP '2026-12-10 08:09:50.778909', '1', TIMESTAMP '2026-12-10 08:09:50.778909', '1', 0);  
CREATE INDEX "public"."idx_research_card_lesson" ON "public"."t_research_lesson_card"("lesson_id" NULLS FIRST, "sort_no" NULLS FIRST);         
CREATE CACHED TABLE "public"."t_research_exam_paper"(
    "id" CHARACTER VARYING(32) NOT NULL,
    "name" CHARACTER VARYING(200) NOT NULL,
    "district" CHARACTER VARYING(100),
    "school" CHARACTER VARYING(100),
    "semester" CHARACTER VARYING(32),
    "grade" CHARACTER VARYING(32),
    "subject" CHARACTER VARYING(32),
    "exam_type" CHARACTER VARYING(32),
    "total_score" DECIMAL(6, 1) DEFAULT 0 NOT NULL,
    "pdf_url" CHARACTER VARYING(500),
    "status" CHARACTER VARYING(16) DEFAULT 'DRAFT' NOT NULL,
    "plan_id" CHARACTER VARYING(32),
    "reject_reason" CHARACTER VARYING(500),
    "owner_name" CHARACTER VARYING(64),
    "submit_by" CHARACTER VARYING(32),
    "submit_at" TIMESTAMP,
    "approve_by" CHARACTER VARYING(32),
    "approve_at" TIMESTAMP,
    "create_at" TIMESTAMP,
    "create_by" CHARACTER VARYING(32),
    "update_at" TIMESTAMP,
    "update_by" CHARACTER VARYING(32),
    "is_deleted" TINYINT DEFAULT 0 NOT NULL
);           
ALTER TABLE "public"."t_research_exam_paper" ADD CONSTRAINT "public"."CONSTRAINT_B" PRIMARY KEY("id");         
-- 0 +/- SELECT COUNT(*) FROM public.t_research_exam_paper;    
CREATE INDEX "public"."idx_research_exam_paper_filter" ON "public"."t_research_exam_paper"("semester" NULLS FIRST, "grade" NULLS FIRST, "subject" NULLS FIRST, "status" NULLS FIRST);          
CREATE CACHED TABLE "public"."t_research_exam_question"(
    "id" CHARACTER VARYING(32) NOT NULL,
    "paper_id" CHARACTER VARYING(32) NOT NULL,
    "no" CHARACTER VARYING(20) NOT NULL,
    "type" CHARACTER VARYING(32),
    "score" DECIMAL(5, 1) DEFAULT 0 NOT NULL,
    "difficulty" CHARACTER VARYING(16),
    "stem" CHARACTER VARYING,
    "answer" CHARACTER VARYING,
    "analysis" CHARACTER VARYING,
    "kp_refs" CHARACTER VARYING,
    "is_key" TINYINT DEFAULT 0 NOT NULL,
    "sort_no" INTEGER DEFAULT 1 NOT NULL,
    "create_at" TIMESTAMP,
    "create_by" CHARACTER VARYING(32),
    "update_at" TIMESTAMP,
    "update_by" CHARACTER VARYING(32),
    "is_deleted" TINYINT DEFAULT 0 NOT NULL
);       
ALTER TABLE "public"."t_research_exam_question" ADD CONSTRAINT "public"."CONSTRAINT_A2" PRIMARY KEY("id");     
-- 0 +/- SELECT COUNT(*) FROM public.t_research_exam_question; 
CREATE INDEX "public"."idx_research_exam_question_paper" ON "public"."t_research_exam_question"("paper_id" NULLS FIRST, "sort_no" NULLS FIRST);
CREATE CACHED TABLE "public"."t_research_paper"(
    "id" CHARACTER VARYING(32) NOT NULL,
    "name" CHARACTER VARYING(200) NOT NULL,
    "semester" CHARACTER VARYING(32),
    "grade" CHARACTER VARYING(32),
    "subject" CHARACTER VARYING(32),
    "plan_id" CHARACTER VARYING(32),
    "total_score" DECIMAL(6, 1) DEFAULT 0 NOT NULL,
    "duration" INTEGER,
    "author" CHARACTER VARYING(64),
    "remark" CHARACTER VARYING(500),
    "is_template" TINYINT DEFAULT 0 NOT NULL,
    "template_name" CHARACTER VARYING(200),
    "template_from" CHARACTER VARYING(32),
    "view_type" CHARACTER VARYING(16),
    "owner_name" CHARACTER VARYING(64),
    "create_at" TIMESTAMP,
    "create_by" CHARACTER VARYING(32),
    "update_at" TIMESTAMP,
    "update_by" CHARACTER VARYING(32),
    "is_deleted" TINYINT DEFAULT 0 NOT NULL
);           
ALTER TABLE "public"."t_research_paper" ADD CONSTRAINT "public"."CONSTRAINT_58" PRIMARY KEY("id");             
-- 0 +/- SELECT COUNT(*) FROM public.t_research_paper;         
CREATE INDEX "public"."idx_research_paper_filter" ON "public"."t_research_paper"("subject" NULLS FIRST, "grade" NULLS FIRST, "is_template" NULLS FIRST);       
CREATE INDEX "public"."idx_research_paper_owner" ON "public"."t_research_paper"("create_by" NULLS FIRST, "is_template" NULLS FIRST);           
CREATE CACHED TABLE "public"."t_research_paper_question"(
    "id" CHARACTER VARYING(32) NOT NULL,
    "paper_id" CHARACTER VARYING(32) NOT NULL,
    "sort_no" INTEGER DEFAULT 1 NOT NULL,
    "source_type" CHARACTER VARYING(16),
    "source_id" CHARACTER VARYING(64),
    "score" DECIMAL(5, 1) DEFAULT 0 NOT NULL,
    "question_snapshot" CHARACTER VARYING,
    "create_at" TIMESTAMP,
    "create_by" CHARACTER VARYING(32),
    "update_at" TIMESTAMP,
    "update_by" CHARACTER VARYING(32),
    "is_deleted" TINYINT DEFAULT 0 NOT NULL
);        
ALTER TABLE "public"."t_research_paper_question" ADD CONSTRAINT "public"."CONSTRAINT_C0" PRIMARY KEY("id");    
-- 0 +/- SELECT COUNT(*) FROM public.t_research_paper_question;
CREATE INDEX "public"."idx_research_paper_question_paper" ON "public"."t_research_paper_question"("paper_id" NULLS FIRST, "sort_no" NULLS FIRST);              
CREATE CACHED TABLE "public"."t_research_resource"(
    "id" CHARACTER VARYING(32) NOT NULL,
    "name" CHARACTER VARYING(200) NOT NULL,
    "url" CHARACTER VARYING(500) NOT NULL,
    "subject" CHARACTER VARYING(32),
    "grade" CHARACTER VARYING(32),
    "category" CHARACTER VARYING(32),
    "intro" CHARACTER VARYING(1000),
    "kp_refs" CHARACTER VARYING,
    "owner_name" CHARACTER VARYING(64),
    "create_at" TIMESTAMP,
    "create_by" CHARACTER VARYING(32),
    "update_at" TIMESTAMP,
    "update_by" CHARACTER VARYING(32),
    "is_deleted" TINYINT DEFAULT 0 NOT NULL
);             
ALTER TABLE "public"."t_research_resource" ADD CONSTRAINT "public"."CONSTRAINT_1" PRIMARY KEY("id");           
-- 0 +/- SELECT COUNT(*) FROM public.t_research_resource;      
CREATE INDEX "public"."idx_research_resource_filter" ON "public"."t_research_resource"("category" NULLS FIRST, "subject" NULLS FIRST, "grade" NULLS FIRST);    
CREATE CACHED TABLE "public"."t_research_lesson_resource"(
    "id" CHARACTER VARYING(32) NOT NULL,
    "lesson_id" CHARACTER VARYING(32) NOT NULL,
    "resource_id" CHARACTER VARYING(32) NOT NULL,
    "sort_no" INTEGER DEFAULT 1 NOT NULL,
    "create_at" TIMESTAMP,
    "create_by" CHARACTER VARYING(32),
    "update_at" TIMESTAMP,
    "update_by" CHARACTER VARYING(32),
    "is_deleted" TINYINT DEFAULT 0 NOT NULL
);             
ALTER TABLE "public"."t_research_lesson_resource" ADD CONSTRAINT "public"."CONSTRAINT_B8" PRIMARY KEY("id");   
-- 0 +/- SELECT COUNT(*) FROM public.t_research_lesson_resource;               
CREATE INDEX "public"."idx_research_lesson_resource" ON "public"."t_research_lesson_resource"("lesson_id" NULLS FIRST, "sort_no" NULLS FIRST); 
CREATE CACHED TABLE "public"."t_research_export_record"(
    "id" CHARACTER VARYING(32) NOT NULL,
    "export_type" CHARACTER VARYING(16),
    "doc_type" CHARACTER VARYING(16),
    "lesson_ids" CHARACTER VARYING,
    "file_path" CHARACTER VARYING(500),
    "status" CHARACTER VARYING(16),
    "error_message" CHARACTER VARYING(500),
    "owner_name" CHARACTER VARYING(64),
    "create_at" TIMESTAMP,
    "create_by" CHARACTER VARYING(32),
    "update_at" TIMESTAMP,
    "update_by" CHARACTER VARYING(32),
    "is_deleted" TINYINT DEFAULT 0 NOT NULL
);        
ALTER TABLE "public"."t_research_export_record" ADD CONSTRAINT "public"."CONSTRAINT_6" PRIMARY KEY("id");      
-- 1 +/- SELECT COUNT(*) FROM public.t_research_export_record; 
INSERT INTO "public"."t_research_export_record" VALUES
('2130941657233821698', 'SINGLE', 'TEACHER', '["2129520075131162626"]', '2130941657233821698.html', 'SUCCESS', NULL, U&'\6559\7814\7ba1\7406\5458', TIMESTAMP '2026-12-10 08:24:16.723588', '1', TIMESTAMP '2026-12-10 08:24:16.723588', '1', 0);       
CREATE INDEX "public"."idx_research_export_owner" ON "public"."t_research_export_record"("create_by" NULLS FIRST, "doc_type" NULLS FIRST);     
ALTER TABLE "public"."t_research_plan" ADD CONSTRAINT "public"."uk_research_plan_published" UNIQUE("semester", "subject", "grade", "class_type", "published_key");             
