package com.sports.platform;

import com.sports.domain.RuleException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Duration;
import java.security.SecureRandom;
import java.util.*;
import java.util.regex.*;
import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import static com.sports.domain.RuleException.require;

@Service
public class Accounts implements ApplicationRunner {
    private final JdbcTemplate db;private final StringRedisTemplate redis;private final TransactionTemplate tx;private final Json json;
    private final JwtTokens jwt;
    private final BCryptPasswordEncoder encoder=new BCryptPasswordEncoder(11);private final String initialAdminPassword;
    public Accounts(JdbcTemplate db,StringRedisTemplate redis,TransactionTemplate tx,Json json,JwtTokens jwt,@Value("${app.admin-password}") String password){this.jwt=jwt;this.db=db;this.redis=redis;this.tx=tx;this.json=json;initialAdminPassword=password;}
    public void run(ApplicationArguments args){
        tx.executeWithoutResult(t->{
            mutex();
            // Any existing administrator is preserved, including its password and enabled state.
            if(db.queryForObject("SELECT COUNT(*) FROM app_user WHERE role='ADMIN'",Integer.class)>0)return;
            String username="admin";int suffix=1;
            while(db.queryForObject("SELECT COUNT(*) FROM app_user WHERE username=?",Integer.class,username)>0)
                username="admin_"+suffix++;
            create(username,initialAdminPassword,"超级管理员","ADMIN");
        });
    }
    public void mutex(){db.queryForObject("SELECT id FROM platform_mutex WHERE id=1 FOR UPDATE",Integer.class);}
    public String register(Map<String,Object> p,String ip){
        limit("register:"+ip,20);return tx.execute(t->{
            mutex();var policy=registrationPolicy();
            require(Boolean.TRUE.equals(policy.get("enabled")),"REGISTRATION_CLOSED","注册暂未开放，请联系管理员");
            boolean needed=Boolean.TRUE.equals(policy.get("codeRequired"));String code=str(p,"registrationCode").trim().toUpperCase(Locale.ROOT).replace("-","");
            if(needed){
                require(code.matches("[A-F0-9]{32}"),"INVALID_REGISTRATION_CODE","注册码无效或已使用");
                require(db.queryForObject("SELECT COUNT(*) FROM registration_code WHERE code=? AND used_by IS NULL",Integer.class,code)==1,"INVALID_REGISTRATION_CODE","注册码无效或已使用");
            }
            String id=create(str(p,"username"),str(p,"password"),str(p,"nickname"),"USER");
            if(needed)require(db.update("UPDATE registration_code SET used_by=?,used_at=CURRENT_TIMESTAMP(6) WHERE code=? AND used_by IS NULL",id,code)==1,"INVALID_REGISTRATION_CODE","注册码无效或已使用");
            return id;
        });
    }
    public Map<String,Object> registrationPolicy(){
        var row=db.queryForMap("SELECT * FROM registration_policy WHERE id=1");
        return Map.of("enabled",Boolean.TRUE.equals(row.get("enabled"))||Integer.valueOf(1).equals(row.get("enabled")),"codeRequired",Boolean.TRUE.equals(row.get("code_required"))||Integer.valueOf(1).equals(row.get("code_required")),"version",row.get("version"));
    }
    public Object saveRegistrationPolicy(String actor,Map<String,Object> p){
        requireAdmin(actor);require(p.get("enabled") instanceof Boolean&&p.get("codeRequired") instanceof Boolean,"VALIDATION","请设置注册开关");
        require(p.get("version") instanceof Number&&((Number)p.get("version")).longValue()==((Number)registrationPolicy().get("version")).longValue(),"VERSION_CONFLICT","注册配置已变化，请重新加载");
        db.update("UPDATE registration_policy SET enabled=?,code_required=?,version=version+1 WHERE id=1",p.get("enabled"),p.get("codeRequired"));return registrationPolicy();
    }
    public Object generateRegistrationCodes(String actor,Map<String,Object> p){
        requireAdmin(actor);require(p.get("count") instanceof Number,"VALIDATION","请输入生成数量");double n=((Number)p.get("count")).doubleValue();
        require(n>=1&&n<=500&&n==Math.rint(n),"VALIDATION","每批生成数量为1～500整数");
        String batch=UUID.randomUUID().toString();List<String> codes=new ArrayList<>();SecureRandom random=new SecureRandom();
        for(int i=0;i<(int)n;i++){byte[] bytes=new byte[16];random.nextBytes(bytes);String code=HexFormat.of().withUpperCase().formatHex(bytes);db.update("INSERT INTO registration_code(code,batch_id,created_by) VALUES(?,?,?)",code,batch,actor);codes.add(code);}
        return Map.of("batchId",batch,"codes",codes);
    }
    public Object registrationCodes(String actor,Map<String,Object> p){
        requireAdmin(actor);String status=str(p,"status");require(Set.of("","unused","used").contains(status),"VALIDATION","无效状态");
        Object raw=p.getOrDefault("page",1);require(raw instanceof Number,"VALIDATION","无效页码");double page=((Number)raw).doubleValue();require(page>=1&&page<=100000&&page==Math.rint(page),"VALIDATION","无效页码");
        String where=status.equals("unused")?" WHERE c.used_by IS NULL":status.equals("used")?" WHERE c.used_by IS NOT NULL":"";
        var rows=db.queryForList("SELECT c.code,c.batch_id,c.created_by,c.used_by,CAST(UNIX_TIMESTAMP(c.created_at)*1000 AS UNSIGNED) AS created_at,CAST(UNIX_TIMESTAMP(c.used_at)*1000 AS UNSIGNED) AS used_at,u.username AS used_username,u.nickname AS used_nickname,a.username AS created_username FROM registration_code c LEFT JOIN app_user u ON u.id=c.used_by JOIN app_user a ON a.id=c.created_by"+where+" ORDER BY c.created_at DESC,c.code LIMIT 50 OFFSET ?",((int)page-1)*50);
        return Map.of("items",rows,"total",db.queryForObject("SELECT COUNT(*) FROM registration_code c"+where,Long.class),"page",(int)page);
    }
    public String create(String username,String password,String nickname,String role){
        username=username.trim().toLowerCase(Locale.ROOT);require(username.matches("[a-z0-9_]{3,32}"),"VALIDATION","用户名为 3～32 位字母、数字或下划线");validPassword(password);
        require(db.queryForObject("SELECT COUNT(*) FROM app_user WHERE username=?",Integer.class,username)==0,"USERNAME_EXISTS","用户名已存在");
        if(nickname.isBlank())nickname=username;validNickname(nickname);require(Set.of("USER","ADMIN").contains(role),"VALIDATION","无效角色");
        String id=UUID.randomUUID().toString();db.update("INSERT INTO app_user(id,username,password_hash,nickname,role) VALUES(?,?,?,?,?)",id,username,encoder.encode(password),nickname,role);return id;
    }
    public Map<String,Object> login(Map<String,Object> p,String ip){
        limit("login:"+ip,80);String username=str(p,"username").toLowerCase(Locale.ROOT);
        List<Map<String,Object>> rows=db.queryForList("SELECT * FROM app_user WHERE username=?",username);
        require(!rows.isEmpty()&&enabled(rows.getFirst())&&encoder.matches(str(p,"password"),(String)rows.getFirst().get("password_hash")),"LOGIN_FAILED","用户名或密码错误，或账号已停用");
        Map<String,Object> user=rows.getFirst();byte[] bytes=new byte[32];new SecureRandom().nextBytes(bytes);
        String sid=UUID.randomUUID().toString(),refresh=sid+"."+Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        long version=((Number)user.get("auth_version")).longValue();
        boolean remember=Boolean.TRUE.equals(p.get("rememberMe"));long rememberUntil=remember?System.currentTimeMillis()+Duration.ofDays(30).toMillis():0;
        redis.opsForValue().set("sports:session:"+sid,user.get("id")+":"+version+":"+Json.sha(refresh)+":"+jwt.keyVersion()+":"+rememberUntil,remember?Duration.ofDays(30):Duration.ofMinutes(30));
        Map<String,Object> login=new LinkedHashMap<>(jwt.issue((String)user.get("id"),sid,version));login.put("refreshToken",refresh);login.put("rememberUntil",rememberUntil);login.put("user",publicUser(user));return login;
    }
    private String session(JwtTokens.Identity identity){
        String value=redis.opsForValue().get("sports:session:"+identity.session());
        require(value!=null,"UNAUTHENTICATED","连续 30 分钟未操作或登录已失效，请重新登录");
        String[] parts=value.split(":",5);
        require(parts.length>=4&&parts[3].equals(jwt.keyVersion())&&parts[0].equals(identity.user())&&parts[1].equals(Long.toString(identity.version())),"UNAUTHENTICATED","登录已失效，请重新登录");
        validateAccount(identity.user(),identity.version());return value;
    }
    private void validateAccount(String id,long version){
        var rows=db.queryForList("SELECT * FROM app_user WHERE id=?",id);
        require(!rows.isEmpty()&&enabled(rows.getFirst())&&((Number)rows.getFirst().get("auth_version")).longValue()==version,"UNAUTHENTICATED","账号状态已变化，请重新登录");
    }
    public String authenticate(String token){var identity=jwt.parse(token);session(identity);return identity.user();}
    public Map<String,Object> refresh(String refresh){
        require(refresh!=null&&refresh.matches("[a-f0-9-]{36}\\.[A-Za-z0-9_-]{43}"),"UNAUTHENTICATED","登录已失效，请重新登录");
        String sid=refresh.substring(0,36),value=redis.opsForValue().get("sports:session:"+sid);
        require(value!=null,"UNAUTHENTICATED","登录已过期，请重新登录");String[] parts=value.split(":",5);
        require(parts.length>=4&&parts[3].equals(jwt.keyVersion())&&java.security.MessageDigest.isEqual(parts[2].getBytes(java.nio.charset.StandardCharsets.US_ASCII),Json.sha(refresh).getBytes(java.nio.charset.StandardCharsets.US_ASCII)),"UNAUTHENTICATED","登录已失效，请重新登录");
        long version=Long.parseLong(parts[1]);validateAccount(parts[0],version);
        // Renewal does not count as user activity and never creates or extends a Redis session.
        var issued=new LinkedHashMap<String,Object>(jwt.issue(parts[0],sid,version));issued.put("rememberUntil",parts.length==5?Long.parseLong(parts[4]):0);return issued;
    }
    public void touch(String token){
        var identity=jwt.parse(token);String value=session(identity);
        String[] parts=value.split(":",5);if(parts.length==5&&Long.parseLong(parts[4])>0)return; // Remembered sessions retain their fixed 30-day deadline.
        Long changed=redis.execute(new org.springframework.data.redis.core.script.DefaultRedisScript<Long>("if redis.call('get',KEYS[1]) == ARGV[1] then return redis.call('expire',KEYS[1],1800) else return 0 end",Long.class),List.of("sports:session:"+identity.session()),value);
        require(Long.valueOf(1).equals(changed),"UNAUTHENTICATED","登录已失效，请重新登录");
    }
    public void logout(String token){if(token!=null){var identity=jwt.forLogout(token);redis.delete("sports:session:"+identity.session());}}
    public Map<String,Object> user(String id){List<Map<String,Object>> rows=db.queryForList("SELECT * FROM app_user WHERE id=?",id);require(!rows.isEmpty(),"NOT_FOUND","用户不存在");return rows.getFirst();}
    public boolean admin(String id){return "ADMIN".equals(user(id).get("role"));}
    public void requireAdmin(String id){require(admin(id),"FORBIDDEN","需要超级管理员权限");}
    public Map<String,Object> publicUser(Map<String,Object> u){Map<String,Object> out=new LinkedHashMap<>();for(String key:List.of("id","username","nickname","avatar","role","enabled","current_room","last_room"))out.put(key,u.get(key));return out;}
    public List<Map<String,Object>> users(){return db.queryForList("SELECT * FROM app_user ORDER BY created_at").stream().map(this::publicUser).toList();}
    public void update(String actor,String target,Map<String,Object> p){
        boolean isAdmin=admin(actor);require(actor.equals(target)||isAdmin,"FORBIDDEN","不能修改其他用户");Map<String,Object> old=user(target);
        if(p.containsKey("username")){require(isAdmin,"FORBIDDEN","只有管理员可以修改用户名");String username=str(p,"username").trim().toLowerCase(Locale.ROOT);require(username.matches("[a-z0-9_]{3,32}"),"VALIDATION","用户名为 3～32 位字母、数字或下划线");require(db.queryForObject("SELECT COUNT(*) FROM app_user WHERE username=? AND id<>?",Integer.class,username,target)==0,"USERNAME_EXISTS","用户名已存在");db.update("UPDATE app_user SET username=? WHERE id=?",username,target);}
        if(p.containsKey("nickname")){String n=str(p,"nickname");validNickname(n);db.update("UPDATE app_user SET nickname=? WHERE id=?",n,target);}
        if(p.containsKey("avatar")){String avatar=str(p,"avatar");validateAvatar(avatar);db.update("UPDATE app_user SET avatar=? WHERE id=?",avatar,target);}
        if(p.containsKey("newPassword")){
            if(!isAdmin||actor.equals(target))require(encoder.matches(str(p,"oldPassword"),(String)old.get("password_hash")),"PASSWORD_INCORRECT","原密码错误");
            String password=str(p,"newPassword");validPassword(password);db.update("UPDATE app_user SET password_hash=?,auth_version=auth_version+1 WHERE id=?",encoder.encode(password),target);
        }
        if(p.containsKey("role")||p.containsKey("enabled")){
            require(isAdmin,"FORBIDDEN","只有超级管理员能设置角色或账号状态");
            String role=p.containsKey("role")?str(p,"role"):Objects.toString(old.get("role"));boolean active=p.containsKey("enabled")?Boolean.TRUE.equals(p.get("enabled")):enabled(old);
            require(Set.of("ADMIN","USER").contains(role),"VALIDATION","无效角色");
            if(old.get("role").equals("ADMIN")&&(!role.equals("ADMIN")||!active))require(db.queryForObject("SELECT COUNT(*) FROM app_user WHERE role='ADMIN' AND enabled=TRUE AND id<>?",Integer.class,target)>0,"LAST_ADMIN","必须保留至少一个有效超级管理员");
            db.update("UPDATE app_user SET role=?,enabled=?,auth_version=auth_version+1 WHERE id=?",role,active,target);
        }
        if(isAdmin)db.update("INSERT INTO admin_audit(actor,action,target,detail_json) VALUES(?,?,?,?)",actor,"USER_UPDATE",target,json.write(Map.of("fields",p.keySet())));
    }
    public void limit(String key,int max){Long n=redis.opsForValue().increment("sports:rate:"+key);if(n!=null&&n==1)redis.expire("sports:rate:"+key,Duration.ofMinutes(10));require(n==null||n<=max,"RATE_LIMITED","请求过于频繁，请稍后再试");}
    private static void validPassword(String p){require(p.length()>=8&&p.length()<=72,"VALIDATION","密码长度为 8～72 个字符");}
    private static void validNickname(String n){require(!n.isBlank()&&n.length()<=48,"VALIDATION","昵称为 1～48 个字符");}
    public static void validateAvatar(String data){
        if(data.isEmpty())return;require(data.length()<=720000,"VALIDATION","头像不能超过 512 KB");
        Matcher m=Pattern.compile("^data:image/(png|jpeg|webp);base64,([A-Za-z0-9+/=]+)$").matcher(data);require(m.matches(),"VALIDATION","请上传 PNG、JPEG 或 WebP 图片");
        try{byte[] bytes=Base64.getDecoder().decode(m.group(2));require(bytes.length<=524288,"VALIDATION","头像不能超过 512 KB");
            // Browser converts supported originals to PNG before upload; native PNG/JPEG are decoded here.
            if(m.group(1).equals("webp")){require(bytes.length>=16&&new String(bytes,0,4).equals("RIFF")&&new String(bytes,8,4).equals("WEBP"),"VALIDATION","无效 WebP");}
            else {try(var stream=ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))){var readers=ImageIO.getImageReaders(stream);require(readers.hasNext(),"VALIDATION","无效图片");var reader=readers.next();try{reader.setInput(stream);require(reader.getWidth(0)<=2048&&reader.getHeight(0)<=2048,"VALIDATION","头像尺寸不能超过 2048×2048");}finally{reader.dispose();}}}
        }catch(RuleException e){throw e;}catch(Exception e){throw new RuleException("VALIDATION","头像无法解码");}
    }
    public static boolean enabled(Map<String,Object> u){Object b=u.get("enabled");return Boolean.TRUE.equals(b)||(b instanceof Number n&&n.intValue()==1);}
    public static String str(Map<String,Object> p,String key){return Objects.toString(p.get(key),"");}
}
