#!/usr/bin/env python3
"""Check INIT.sql against an isolated, disposable MySQL 8 schema.
MYSQL_PASSWORD is required; MYSQL_HOST/PORT/USER and MYSQL_BIN are optional.
Never selects or modifies the application's database.
"""
import os
import subprocess
import uuid
from pathlib import Path

root = Path(__file__).resolve().parents[1]
schema = 'sports_init_check_' + uuid.uuid4().hex[:12]
env = os.environ.copy()
env['MYSQL_PWD'] = env['MYSQL_PASSWORD']
command = [env.get('MYSQL_BIN', 'mysql'), '--default-character-set=utf8mb4', '-N', '-B',
           '-h', env.get('MYSQL_HOST', '127.0.0.1'), '-P', env.get('MYSQL_PORT', '3306'),
           '-u', env.get('MYSQL_USER', 'root')]


def run(sql, database=True):
    result = subprocess.run(command + ([schema] if database else []), input=sql, text=True,
                            env=env, capture_output=True)
    if result.returncode:
        raise RuntimeError(result.stderr)
    return result.stdout.strip()


created = False
try:
    run(f'CREATE DATABASE `{schema}` CHARACTER SET utf8mb4;', False)
    created = True
    sql = (root / 'docs/INIT.sql').read_text()
    run(sql)
    assert run('SELECT COUNT(*) FROM role_definition;') == '36'
    assert run("SELECT version FROM presentation_settings WHERE game_type='SPORTS_MEET';") == '1'
    run("""
INSERT INTO app_user(id,username,password_hash,nickname,role) VALUES('test-user','test-admin','unchanged-hash','管理员','ADMIN');
INSERT INTO room(id,code,name,owner_id,game_type,presentation_json) VALUES('test-room','TEST1234','保留房间','test-user','SPORTS_MEET','{"roles":"keep-this-snapshot"}');
INSERT INTO room_member(id,room_id,user_id,seat) VALUES('test-member','test-room','test-user',1);
INSERT INTO game_instance(id,room_id,game_type,phase,snapshot,state_hash,seed_cipher,rules_hash,track_hash,engine_version)
VALUES('test-game','test-room','SPORTS_MEET','RACE_RESULT','{"keep":true}','hash','cipher','rules','track','1.0.0');
CREATE TABLE flyway_schema_history(installed_rank INT PRIMARY KEY,version VARCHAR(50));
INSERT INTO flyway_schema_history VALUES(1,'10');
UPDATE room_policy SET idle_minutes=90,version=7;
UPDATE registration_policy SET enabled=FALSE,code_required=TRUE,version=4;
INSERT INTO registration_code(code,batch_id,created_by,used_by,used_at) VALUES('AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA','test-batch','test-user','test-user',CURRENT_TIMESTAMP(6));
INSERT INTO presentation_settings(game_type,version,settings_json) VALUES('OTHER_GAME',12,'{"keep":true}');
UPDATE role_definition SET name='改过的名字',description='改过的说明',speech_self='改过的台词' WHERE id='LOVEABLE_LOSER';
UPDATE presentation_settings SET settings_json='{"old":"speech"}' WHERE game_type='SPORTS_MEET';
""")
    tables = ['app_user', 'room', 'room_member', 'game_instance', 'flyway_schema_history', 'room_policy', 'registration_policy', 'registration_code']
    before = {name: run(f'SELECT * FROM {name};') for name in tables}
    for version in [2, 3]:
        run(sql)
        assert run('SELECT COUNT(*) FROM role_definition;') == '36'
        assert run("SELECT version FROM presentation_settings WHERE game_type='SPORTS_MEET';") == str(version)
        assert run("SELECT name,speech_self FROM role_definition WHERE id='LOVEABLE_LOSER';") == '小可怜\t我好可怜...'
        assert run("SELECT name,original_name FROM role_definition WHERE id='BABA_YAGA';") == '芭芭雅嘎\t芭芭雅嗄'
        assert run("SELECT settings_json FROM presentation_settings WHERE game_type='SPORTS_MEET';") == '{}'
        assert run("SELECT version FROM presentation_settings WHERE game_type='OTHER_GAME';") == '12'
        assert before == {name: run(f'SELECT * FROM {name};') for name in tables}
    print('PASS: empty-schema import and two repeat resets; 36 defaults restored; configuration version increased; business data, room snapshots, other games, room policy and migration history preserved.')
finally:
    if created:
        run(f'DROP DATABASE `{schema}`;', False)
        print('Temporary verification schema removed.')
