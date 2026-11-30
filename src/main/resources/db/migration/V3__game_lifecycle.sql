ALTER TABLE game_instance ADD COLUMN lifecycle VARCHAR(16) NOT NULL DEFAULT 'ACTIVE';
UPDATE game_instance SET lifecycle='COMPLETED' WHERE phase='MATCH_RESULT';
UPDATE game_instance g LEFT JOIN room r ON r.active_game=g.id SET g.lifecycle='ABORTED' WHERE r.id IS NULL AND g.phase<>'MATCH_RESULT';
