package com.sports.platform;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"app.admin-password=BootstrapTestOnly123!","app.jwt.secret=integration-test-only-jwt-secret-32-bytes-minimum",
 "spring.datasource.url=jdbc:mysql://127.0.0.1:3306/sports_meet_it?createDatabaseIfNotExist=true&connectionTimeZone=UTC&allowPublicKeyRetrieval=true&useSSL=false",
 "app.seed-encryption-key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=","spring.task.scheduling.enabled=false","debug=false","logging.level.org.springframework=ERROR"})
@Transactional
class AdminBootstrapTest {
 @Autowired Accounts accounts;
 @Autowired JdbcTemplate db;
 @Test void createsAdminWhenOnlyOrdinaryUsersExistWithoutChangingThem(){
  accounts.mutex();
  db.update("UPDATE app_user SET role='USER'");
  if(db.queryForObject("SELECT COUNT(*) FROM app_user WHERE username='admin'",Integer.class)==0)
   accounts.create("admin","Ordinary123!","普通用户","USER");
  var before=db.queryForList("SELECT * FROM app_user ORDER BY id");
  accounts.run(null);
  assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM app_user WHERE role='ADMIN'",Integer.class));
  var admin=db.queryForMap("SELECT * FROM app_user WHERE role='ADMIN'");
  assertNotEquals("admin",admin.get("username"));
  assertTrue(new BCryptPasswordEncoder().matches("BootstrapTestOnly123!",(String)admin.get("password_hash")));
  assertEquals(before,db.queryForList("SELECT * FROM app_user WHERE role='USER' ORDER BY id"));
  accounts.run(null);
  assertEquals(admin,db.queryForMap("SELECT * FROM app_user WHERE role='ADMIN'"));
 }
 @Test void preservesExistingRenamedDisabledAdminAndPassword(){
  accounts.mutex();
  db.update("UPDATE app_user SET role='USER'");
  String id=accounts.create("owner_"+java.util.UUID.randomUUID().toString().substring(0,8),"KeepOriginal123!","自定义管理员","ADMIN");
  db.update("UPDATE app_user SET enabled=FALSE,auth_version=8 WHERE id=?",id);
  var before=db.queryForList("SELECT * FROM app_user ORDER BY id");
  accounts.run(null);accounts.run(null);
  assertEquals(before,db.queryForList("SELECT * FROM app_user ORDER BY id"));
 }
}
