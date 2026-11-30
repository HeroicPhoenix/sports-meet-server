package com.sports.game;
import com.sports.domain.Role;
import com.sports.platform.*;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ApplicationArguments;
import org.springframework.core.annotation.Order;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.*;
import static com.sports.domain.RuleException.require;
@Service
@Order(-100)
public class SpeechSettings implements ApplicationRunner {
 private final JdbcTemplate db;private final Json json;private final TransactionTemplate tx;
 public SpeechSettings(JdbcTemplate db,Json json,TransactionTemplate tx){this.db=db;this.json=json;this.tx=tx;}
 public void run(ApplicationArguments args){tx.executeWithoutResult(t->{
  db.queryForObject("SELECT id FROM platform_mutex WHERE id=1 FOR UPDATE",Integer.class);
  var ids=new HashSet<>(db.queryForList("SELECT id FROM role_definition",String.class));
  var expected=new HashSet<>(Arrays.stream(Role.values()).map(Enum::name).toList());
  if(!ids.equals(expected)||db.queryForObject("SELECT COUNT(*) FROM role_definition WHERE original_name='' OR nature NOT IN ('A','P','M')",Integer.class)>0)
   throw new IllegalStateException("Role database configuration is incomplete; restore role data from docs/INIT.sql. No code defaults will be generated.");
  // Existing rooms receive one snapshot at upgrade; it is never overwritten later.
  db.update("UPDATE room SET presentation_json=? WHERE presentation_json IS NULL",json.write(snapshot()));
 });}
 private long version(){return db.queryForObject("SELECT version FROM presentation_settings WHERE game_type='SPORTS_MEET'",Long.class);}
 public List<Map<String,Object>> roles(){
  return db.queryForList("SELECT id,name,description,source_ref AS sourceRef,speech_self AS self,speech_other AS other,speech_trip AS trip,original_name AS originalName,nature FROM role_definition ORDER BY sort_order,id");
 }
 public Map<String,Object> read(){
  Map<String,Object> lines=new LinkedHashMap<>();for(var r:roles())lines.put(r.get("id").toString(),Map.of("self",r.get("self"),"other",r.get("other"),"trip",r.get("trip")));
  return Map.of("version",version(),"roles",lines);
 }
 public Map<String,Object> catalog(){return Map.of("version",version(),"roles",roles());}
 public Map<String,Object> snapshot(){return Map.of("version",version(),"roles",roles(),"speech",read());}
 public Map<String,Object> forRoom(String roomId){return json.map(db.queryForObject("SELECT presentation_json FROM room WHERE id=?",String.class,roomId));}
 public Object save(Map<String,Object> p){
  checkVersion(p);var input=PlatformService.map(p.get("roles"));require(input.size()==Role.values().length,"VALIDATION","请提供全部角色的配置");
  for(Role role:Role.values()){
   var v=PlatformService.map(input.get(role.name()));
   db.update("UPDATE role_definition SET speech_self=?,speech_other=?,speech_trip=? WHERE id=?",text(v,"self",40,true),text(v,"other",40,true),text(v,"trip",40,true),role.name());
  }
  advance();return read();
 }
 public Object saveRoles(Map<String,Object> p){
  checkVersion(p);require(p.get("roles") instanceof List<?>,"VALIDATION","请提供全部角色资料");
  var input=(List<?>)p.get("roles");require(input.size()==Role.values().length,"VALIDATION","请提供全部角色资料");
  Set<String> seen=new HashSet<>();for(Object item:input){var r=PlatformService.map(item);String id=Accounts.str(r,"id");
   require(Arrays.stream(Role.values()).anyMatch(role->role.name().equals(id))&&seen.add(id),"VALIDATION","角色标识无效或重复");
   db.update("UPDATE role_definition SET name=?,description=?,source_ref=? WHERE id=?",text(r,"name",48,false),text(r,"description",2000,false),text(r,"sourceRef",80,true),id);
  }
  advance();return catalog();
 }
 private void checkVersion(Map<String,Object> p){require(p.containsKey("version")&&PlatformService.number(p.get("version"))==version(),"VERSION_CONFLICT","角色配置已被修改，请重新加载");}
 private void advance(){db.update("UPDATE presentation_settings SET version=version+1 WHERE game_type='SPORTS_MEET'");}
 private String text(Map<String,Object> p,String key,int max,boolean empty){Object v=p.get(key);require(v instanceof String,"VALIDATION","缺少文本字段："+key);String s=((String)v).trim();require(s.length()<=max&&(empty||!s.isEmpty()),"VALIDATION",key+" 长度无效，最多 "+max+" 字");return s;}
}
