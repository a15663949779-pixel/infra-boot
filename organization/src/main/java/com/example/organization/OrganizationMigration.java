package com.example.organization;
import javax.sql.DataSource;
import java.sql.Connection;
import java.nio.charset.StandardCharsets;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.stereotype.Component;
import lombok.RequiredArgsConstructor;
/** Additive, idempotent startup migration; named lock coordinates multiple application nodes. */
@Component
@RequiredArgsConstructor
public class OrganizationMigration implements ApplicationRunner {
 private static final int SCHEMA_VERSION=1;
 private final DataSource dataSource;
 @Override public void run(ApplicationArguments args) throws Exception {
  try(Connection c=dataSource.getConnection()) {
   try(var st=c.createStatement();var rs=st.executeQuery("SELECT GET_LOCK('infraboot_organization_schema_v1',60)")) {
    if(!rs.next() || rs.getInt(1)!=1) throw new IllegalStateException("机构表初始化锁获取失败");
   }
   try {
    // Seeds are installation data. Replaying them on every restart would undo
    // an administrator's deliberate deletion of an unused dictionary or menu.
    try(var st=c.createStatement()) {
     st.execute("CREATE TABLE IF NOT EXISTS sys_org_schema_version (version INT PRIMARY KEY,applied_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
    }
    boolean applied;
    try(var st=c.prepareStatement("SELECT COUNT(*) FROM sys_org_schema_version WHERE version=?")) {
     st.setInt(1,SCHEMA_VERSION);
     try(var rs=st.executeQuery()){rs.next();applied=rs.getInt(1)>0;}
    }
    if(!applied){
     ScriptUtils.executeSqlScript(c,new EncodedResource(new ClassPathResource("db/organization.sql"),StandardCharsets.UTF_8));
     if(!c.getAutoCommit())c.commit();
    }
   }
   finally { try(var st=c.createStatement()){st.execute("SELECT RELEASE_LOCK('infraboot_organization_schema_v1')");} }
  }
 }
}
