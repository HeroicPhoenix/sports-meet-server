ALTER TABLE room ADD COLUMN waiting_since TIMESTAMP(6) NULL DEFAULT CURRENT_TIMESTAMP(6), ADD INDEX ix_room_waiting(status,waiting_since);
UPDATE room SET waiting_since=CASE WHEN status='LOBBY' THEN created_at ELSE NULL END;
UPDATE room r JOIN game_instance g ON g.id=r.active_game SET r.waiting_since=g.updated_at WHERE r.status='PLAYING' AND g.phase='MATCH_RESULT';
CREATE TABLE room_policy (
 id INT PRIMARY KEY,
 idle_minutes INT NOT NULL DEFAULT 60,
 version BIGINT NOT NULL DEFAULT 0,
 CHECK (idle_minutes BETWEEN 1 AND 10080)
);
INSERT INTO room_policy(id,idle_minutes,version) VALUES(1,60,0);
