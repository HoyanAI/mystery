-- 名称仅作展示。旧版本和未填写名称的新版本沿用版本号。
ALTER TABLE gs_questionnaire_version ADD COLUMN version_name varchar(64);
COMMENT ON COLUMN gs_questionnaire_version.version_name IS '发布时填写的版本名称，留空时显示系统版本号';
