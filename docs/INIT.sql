-- MySQL 8 初始化 / 重置默认展示资料（V10，可重复执行）。
-- 在 SQL 客户端先选中目标数据库，然后执行本文件全部内容。
-- 空库：创建全部业务表并写入默认数据；已有 V10 库：保留现有表和业务数据。
-- 每次执行都会清空 role_definition，重新插入 36 个角色的名称、技能说明与三类气泡。
-- 因此管理员修改过的角色资料/台词也会恢复默认；用户、房间、比赛、回放和房间配置快照不变。
-- 保留已有房间超时设置，不重置管理员账户；没有管理员时仍由后端启动时创建。
-- 本文件不修改 Flyway 历史，不代替旧版数据库的结构升级；旧库请先由后端迁移至 V10。
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS `platform_mutex` (
  `id` int NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `app_user` (
  `id` varchar(36) NOT NULL,
  `username` varchar(32) NOT NULL,
  `password_hash` varchar(100) NOT NULL,
  `nickname` varchar(48) NOT NULL,
  `avatar` mediumtext,
  `role` varchar(16) NOT NULL DEFAULT 'USER',
  `enabled` tinyint(1) NOT NULL DEFAULT '1',
  `auth_version` int NOT NULL DEFAULT '0',
  `current_room` varchar(36) DEFAULT NULL,
  `last_room` varchar(36) DEFAULT NULL,
  `created_at` timestamp(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`),
  UNIQUE KEY `username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `room` (
  `id` varchar(36) NOT NULL,
  `code` varchar(8) NOT NULL,
  `name` varchar(64) NOT NULL,
  `owner_id` varchar(36) NOT NULL,
  `game_type` varchar(32) NOT NULL,
  `status` varchar(24) NOT NULL DEFAULT 'LOBBY',
  `version` bigint NOT NULL DEFAULT '0',
  `active_game` varchar(36) DEFAULT NULL,
  `decision_seconds` int NOT NULL DEFAULT '0',
  `created_at` timestamp(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `waiting_since` timestamp(6) NULL DEFAULT CURRENT_TIMESTAMP(6),
  `presentation_json` json DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `code` (`code`),
  KEY `owner_id` (`owner_id`),
  KEY `ix_room_waiting` (`status`,`waiting_since`),
  CONSTRAINT `room_ibfk_1` FOREIGN KEY (`owner_id`) REFERENCES `app_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `room_member` (
  `id` varchar(36) NOT NULL,
  `room_id` varchar(36) NOT NULL,
  `user_id` varchar(36) NOT NULL,
  `seat` int NOT NULL,
  `ready` tinyint(1) NOT NULL DEFAULT '0',
  `active` tinyint(1) NOT NULL DEFAULT '1',
  `joined_at` timestamp(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_membership` (`room_id`,`user_id`),
  KEY `user_id` (`user_id`),
  CONSTRAINT `room_member_ibfk_1` FOREIGN KEY (`room_id`) REFERENCES `room` (`id`),
  CONSTRAINT `room_member_ibfk_2` FOREIGN KEY (`user_id`) REFERENCES `app_user` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `game_instance` (
  `id` varchar(36) NOT NULL,
  `room_id` varchar(36) NOT NULL,
  `game_type` varchar(32) NOT NULL,
  `version` bigint NOT NULL DEFAULT '0',
  `seq` bigint NOT NULL DEFAULT '0',
  `phase` varchar(32) NOT NULL,
  `snapshot` json NOT NULL,
  `state_hash` char(64) NOT NULL,
  `seed_cipher` text NOT NULL,
  `rules_hash` char(64) NOT NULL,
  `track_hash` char(64) NOT NULL,
  `engine_version` varchar(32) NOT NULL,
  `needs_resume` tinyint(1) NOT NULL DEFAULT '0',
  `updated_at` timestamp(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  `lifecycle` varchar(16) NOT NULL DEFAULT 'ACTIVE',
  PRIMARY KEY (`id`),
  KEY `room_id` (`room_id`),
  CONSTRAINT `game_instance_ibfk_1` FOREIGN KEY (`room_id`) REFERENCES `room` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `command_receipt` (
  `requester` varchar(80) NOT NULL,
  `command_id` varchar(100) NOT NULL,
  `request_hash` char(64) NOT NULL,
  `command_type` varchar(48) NOT NULL,
  `game_id` varchar(36) DEFAULT NULL,
  `request_json` json NOT NULL,
  `result_json` json NOT NULL,
  `created_at` timestamp(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`requester`,`command_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `game_event` (
  `game_id` varchar(36) NOT NULL,
  `seq` bigint NOT NULL,
  `version` bigint NOT NULL,
  `visibility` varchar(80) NOT NULL,
  `event_json` json NOT NULL,
  PRIMARY KEY (`game_id`,`seq`),
  CONSTRAINT `game_event_ibfk_1` FOREIGN KEY (`game_id`) REFERENCES `game_instance` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `game_random_draw` (
  `game_id` varchar(36) NOT NULL,
  `cursor_before` bigint NOT NULL,
  `cursor_after` bigint NOT NULL,
  `version` bigint NOT NULL,
  `purpose` varchar(64) NOT NULL,
  `bound_value` int NOT NULL,
  `result_value` int NOT NULL,
  PRIMARY KEY (`game_id`,`cursor_before`),
  CONSTRAINT `game_random_draw_ibfk_1` FOREIGN KEY (`game_id`) REFERENCES `game_instance` (`id`),
  CONSTRAINT `game_random_draw_chk_1` CHECK (((`bound_value` > 0) and (`result_value` >= 0) and (`result_value` < `bound_value`)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `game_checkpoint` (
  `game_id` varchar(36) NOT NULL,
  `version` bigint NOT NULL,
  `snapshot` json NOT NULL,
  `state_hash` char(64) NOT NULL,
  `command_type` varchar(48) NOT NULL,
  `actor` varchar(80) NOT NULL,
  `payload` json NOT NULL,
  PRIMARY KEY (`game_id`,`version`),
  CONSTRAINT `game_checkpoint_ibfk_1` FOREIGN KEY (`game_id`) REFERENCES `game_instance` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `game_decision` (
  `id` varchar(120) NOT NULL,
  `game_id` varchar(36) NOT NULL,
  `controller_id` varchar(36) NOT NULL,
  `actor_id` varchar(48) NOT NULL,
  `status` varchar(16) NOT NULL,
  `deadline` timestamp(6) NULL DEFAULT NULL,
  `decision_json` json NOT NULL,
  PRIMARY KEY (`id`),
  KEY `game_id` (`game_id`),
  KEY `ix_deadline` (`status`,`deadline`),
  CONSTRAINT `game_decision_ibfk_1` FOREIGN KEY (`game_id`) REFERENCES `game_instance` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `outbox` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `room_id` varchar(36) DEFAULT NULL,
  `status` varchar(16) NOT NULL DEFAULT 'READY',
  `attempts` int NOT NULL DEFAULT '0',
  `created_at` timestamp(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `lease_owner` varchar(36) DEFAULT NULL,
  `lease_until` timestamp(6) NULL DEFAULT NULL,
  `delivered_at` timestamp(6) NULL DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `ix_ready` (`status`,`id`),
  KEY `ix_outbox_lease` (`status`,`lease_until`,`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `admin_audit` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `actor` varchar(36) NOT NULL,
  `action` varchar(48) NOT NULL,
  `target` varchar(80) NOT NULL,
  `detail_json` json NOT NULL,
  `created_at` timestamp(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `presentation_settings` (
  `game_type` varchar(40) NOT NULL,
  `version` bigint NOT NULL DEFAULT '0',
  `settings_json` json NOT NULL,
  `updated_at` timestamp(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`game_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `room_policy` (
  `id` int NOT NULL,
  `idle_minutes` int NOT NULL DEFAULT '60',
  `version` bigint NOT NULL DEFAULT '0',
  PRIMARY KEY (`id`),
  CONSTRAINT `room_policy_chk_1` CHECK ((`idle_minutes` between 1 and 10080))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `role_definition` (
  `id` varchar(40) NOT NULL,
  `name` varchar(48) NOT NULL,
  `description` text NOT NULL,
  `source_ref` varchar(80) NOT NULL,
  `speech_self` varchar(40) NOT NULL,
  `speech_other` varchar(40) NOT NULL,
  `speech_trip` varchar(40) NOT NULL,
  `sort_order` int NOT NULL,
  `original_name` varchar(48) NOT NULL DEFAULT '',
  `nature` varchar(1) NOT NULL DEFAULT '',
  `updated_at` timestamp(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS registration_policy (
 id INT NOT NULL PRIMARY KEY,
 enabled BOOLEAN NOT NULL DEFAULT TRUE,
 code_required BOOLEAN NOT NULL DEFAULT FALSE,
 version BIGINT NOT NULL DEFAULT 0
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT IGNORE INTO registration_policy(id) VALUES(1);
CREATE TABLE IF NOT EXISTS registration_code (
 code VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL PRIMARY KEY,
 batch_id VARCHAR(36) NOT NULL,
 created_by VARCHAR(36) NOT NULL,
 created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 used_by VARCHAR(36) NULL,
 used_at TIMESTAMP(6) NULL,
 KEY ix_registration_batch(batch_id),
 KEY ix_registration_created(created_at,code),
 CONSTRAINT fk_registration_creator FOREIGN KEY(created_by) REFERENCES app_user(id),
 CONSTRAINT fk_registration_user FOREIGN KEY(used_by) REFERENCES app_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- DDL 与数据重置分开：以下事务保证正常执行时，新建房间不会读到半套角色资料。
START TRANSACTION;
INSERT INTO platform_mutex(id) VALUES(1) ON DUPLICATE KEY UPDATE id=id;
-- 与后端修改配置/创建房间使用相同的互斥行。
SELECT id FROM platform_mutex WHERE id=1 FOR UPDATE;

-- 平台参数只补缺失值，不覆盖管理员已设置的超时时间。
INSERT INTO room_policy(id,idle_minutes,version) VALUES(1,60,0)
ON DUPLICATE KEY UPDATE id=id;
INSERT INTO presentation_settings(game_type,version,settings_json) VALUES('SPORTS_MEET',0,'{}')
ON DUPLICATE KEY UPDATE game_type=game_type;

-- 仅清理角色资料表，再统一插入当前默认信息；不清理任何业务表或房间快照。
DELETE FROM role_definition;

INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('ALCHEMIST','炼金术士','我的投掷结果为1或2时，可以改为前进4格','SRC-07-R01','看我的！','我也来啦！','哎呀！',0,'炼金术士','A');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('BLIMP','飞艇','赛程前半段（<15），我的投掷移动步数+3。赛程后半段（≥15），我的投掷移动步数-1','SRC-07-R02','看我的！','我也来啦！','哎呀！',1,'飞艇','P');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('COACH','教练','停留在我地盘中的所有选手（包括我），投掷移动步数+1','SRC-07-R03','看我的！','我也来啦！','哎呀！',2,'教练','P');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('BABA_YAGA','芭芭雅嘎','任何选手停留在我的地盘，或者我停留在任何选手的地盘，对方被绊倒','SRC-07-R04','别想站稳！','我也来啦！','哎呀！',3,'芭芭雅嗄','A');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('CENTAUR','半人马','我超过任何对手时，对方后退2格','SRC-07-R05','回去吧你！','我也来啦！','哎呀！',4,'半人马','A');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('COPYCAT','模仿猫','我复制目前处于第一名的选手的能力。若有多名选手，我可以选择其中1名','SRC-07-R06','开始复制！','我也来啦！','哎呀！',5,'模仿猫','P');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('BANANA','香蕉人','任何超过我的选手，对方被绊倒','SRC-07-R07','看我的！','摔倒吧你！','哎呀！',6,'香蕉人','A');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('CHEERLEADER','拉拉队','我的回合开始时，可以让最落后地盘中的所有选手前进2格，且我前进1格','SRC-07-R08','加油助威！','我也来啦！','哎呀！',7,'拉拉队','A');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('DICEMONGER','骰子商人','我为所有选手提供1次额外的重新投掷机会。若对手使用该机会，则我前进1格','SRC-07-R09','谢谢惠顾！','谢谢惠顾','哎呀！',8,'骰子商人','M');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('DUELIST','决斗者','任何选手与我处于同一地盘时，可以与其决斗。双方各投掷1个骰子，点数高者前进2格，平局时我获胜','SRC-07-R10','来决斗！','我也来啦！','哎呀！',9,'决斗者','A');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('GENIUS','天才','我的回合开始时，预测我的投掷结果，若猜对则进行额外1个回合','SRC-07-R11','神机妙算！','我也来啦！','哎呀！',10,'天才','M');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('HECKLER','乐子人','任何选手回合开始前后的距离相差不超过1格时，我前进2格','SRC-07-R12','哈哈！','我也来啦！','哎呀！',11,'乐子人','A');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('EGG','蛋蛋','比赛开始时，从独立变身池随机抽取3种不同角色，选择1种变身；可以与场上角色重复，不消耗选秀牌，保留自己的控制者和积分归属','SRC-07-R13','破蛋重生！','我也来啦！','哎呀！',12,'蛋蛋','A');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('GUNK','黏糊糊','对手的投掷移动步数-1','SRC-07-R14','都慢点走！','我也来啦！','哎呀！',13,'黏糊糊','P');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('HUGE_BABY','巨婴','除起点与终点外，任何选手不得停留在我的地盘，若停留则传送至我的身后，且过程中不算作与我停留在一起','SRC-07-R15','别来沾边！','我也来啦！','哎呀！',14,'巨婴','P');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('FLIP_FLOP','人字拖','我可以放弃投掷骰子，改为与任意一名对手交换位置','SRC-07-R16','移形换影！','我也来啦！','哎呀！',15,'人字拖','A');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('HARE','飞兔','我的回合开始时，若我是第一名且孤身一人，则跳过回合。我的投掷移动步数+2','SRC-07-R17','看我的！','我也来啦！','哎呀！',16,'飞兔','P');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('HYPNOTIST','催眠大师','我的回合开始时，可以将任意1名对手传送到我的地盘','SRC-07-R18','过来吧你！','我也来啦！','哎呀！',17,'催眠大师','A');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('INCHWORM','蠕虫','对手投掷出1时，跳过TA的回合，改为我前进1格','SRC-07-R19','让我动动！','我也来啦！','哎呀！',18,'蠕虫','A');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('LEGS','大长腿','我可以放弃投掷骰子，改为前进5格','SRC-07-R20','闲庭信步！','我也来啦！','哎呀！',19,'大长腿','A');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('MASTERMIND','幕后黑手','我的第一回合开始时，预测第一名选手。若猜对则比赛立刻结束，且我获得第二名','SRC-07-R21','看我的！','我也来啦！','哎呀！',20,'幕后黑手','P');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('LACKEY','狗腿子','对手投掷出6时，在TA移动前，我前进2格','SRC-07-R22','老板英明！','我也来啦！','哎呀！',21,'狗腿子','A');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('LOVEABLE_LOSER','小可怜','我的回合开始时，若我是最后一名且孤身一人，则分数+1','SRC-07-R23','我好可怜...','我好可怜','哎呀！',22,'小可怜','A');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('MOUTH','大嘴巴','我停留在任何选手的地盘，且对方孤身一人，吃掉对方（直接淘汰）','SRC-07-R24','嚼嚼嚼！','我也来啦！','哎呀！',23,'大嘴巴','A');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('LEAPTOAD','跳跳蛙','我主动移动（投掷骰子、地图效果、对决胜利）时，跳过其他选手的地盘','SRC-07-R25','超级跳跃！','我也来啦！','哎呀！',24,'跳跳蛙','P');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('MAGICIAN','魔术师','我有2次额外的重新投掷机会','SRC-07-R26','再掷一次！','我也来啦！','哎呀！',25,'魔术师','M');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('PARTY_ANIMAL','派对高手','我的回合开始时，所有对手向我移动1格。每有1名其他选手在我的地盘，我的投掷移动步数+1','SRC-07-R27','哦吼！','我也来啦！','哎呀！',26,'派对高手','M');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('ROCKET_SCIENTIST','火箭专家','我可以前进双倍的“投掷结果”步数，然后绊倒','SRC-07-R28','火箭发射！','我也来啦！','哎呀！',27,'火箭专家','A');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('SISYPHUS','西西弗斯','比赛开始时，分数+4。若我的投掷结果为6，则分数-1，并传送回起点','SRC-07-R29','呜呜呜～','我也来啦！','哎呀！',28,'西西弗斯','A');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('SUCKERFISH','吸盘鱼','我的地盘中若有任意对手移动，我可以选择跟随TA','SRC-07-R30','跟定你了！','我也来啦！','哎呀！',29,'吸盘鱼','A');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('ROMANTIC','恋爱脑','任何选手停留在某个地盘时，若地盘中恰好有2名选手，则我前进1格。若玩家同时移动，不会触发我的效果','SRC-07-R31','看我的！','我也来啦！','哎呀！',30,'恋爱脑','A');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('SKIPPER','船长','任何选手投掷出1时，下个回合由我开始继续游戏','SRC-07-R32','让我插队！','我也来啦！','哎呀！',31,'船长','A');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('THIRD_WHEEL','电灯泡','我的回合开始时，我可以传送到任何恰好有2名选手的地盘','SRC-07-R33','起飞！','我也来啦！','哎呀！',32,'电灯泡','A');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('SCOOCHER','蹭蹭狗','任何选手发动能力时，我前进1格','SRC-07-R34','带我一个！','带我一个！','哎呀！',33,'蹭蹭狗','A');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('STICKLER','死脑筋','对手必须移动与终点距离恰好相同的步数才可以冲线，否则不能移动','SRC-07-R35','我不同意！','我也来啦！','哎呀！',34,'死脑筋','P');
INSERT INTO role_definition(id,name,description,source_ref,speech_self,speech_other,speech_trip,sort_order,original_name,nature) VALUES('TWIN','双胞胎','比赛开始时，从之前所有比赛获胜的选手中，选择1名变成TA','SRC-07-R36','就你了！','我也来啦！','哎呀！',35,'双胞胎','A');

-- 递增版本，阻止重置前打开的管理员编辑页用旧版本覆盖本次结果。
UPDATE presentation_settings
SET version=version+1, settings_json='{}'
WHERE game_type='SPORTS_MEET';
COMMIT;
