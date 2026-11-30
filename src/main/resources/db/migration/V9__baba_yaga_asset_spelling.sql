-- 与 Hunao_Sports_Festival_4.26.2/06_结构化数据/角色与技能.json 核对。
-- 36 个技能说明一致，仅默认角色名存在一个错字；不覆盖管理员名称或旧房间快照。
UPDATE role_definition SET name='芭芭雅嘎' WHERE id='BABA_YAGA' AND name='芭芭雅嗄';
-- original_name 是旧引擎事件文本的映射键，保持不变以兼容回放。
UPDATE presentation_settings SET version=version+1 WHERE game_type='SPORTS_MEET';
