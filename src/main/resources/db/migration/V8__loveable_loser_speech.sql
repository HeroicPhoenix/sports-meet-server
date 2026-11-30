-- 仅升级旧默认台词，保留管理员自定义内容及已有房间的配置快照。
UPDATE role_definition SET speech_self='我好可怜'
WHERE id='LOVEABLE_LOSER' AND speech_self='看我的！';
UPDATE role_definition SET speech_other='我好可怜'
WHERE id='LOVEABLE_LOSER' AND speech_other='我也来啦！';
UPDATE presentation_settings SET version=version+1 WHERE game_type='SPORTS_MEET';
