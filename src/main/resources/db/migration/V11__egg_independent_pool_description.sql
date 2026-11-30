-- Only update the shipped default; retain administrator customizations and existing room snapshots.
UPDATE role_definition SET description='比赛开始时，从独立变身池随机抽取3种不同角色，选择1种变身；可以与场上角色重复，不消耗选秀牌，保留自己的控制者和积分归属' WHERE id='EGG' AND description='比赛开始时，抽取3名新角色，选择1名变成TA';
