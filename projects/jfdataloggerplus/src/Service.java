/** Service
 *
 * Loads init config and records PLC data.
 *
 * @author pquiring
 */

import java.io.*;
import java.util.*;

import javaforce.controls.*;
import javaforce.*;

public class Service {
  private static ArrayList<TagGroup> groups = new ArrayList<>();
  private static Object tagsLock = new Object();

  public static String dataPath;
  public static String databaseName = "jfdataloggerplus";
  public static String logsPath;
  public static String derbyURI;

  public static int delay = 250;

  private static TagListener listener = new TagListener() {
    public void tagChanged(Tag tag, String value) {
      logChange(tag, value);
    }
  };

  public static TagGroup getGroup(PLCID plc_type) {
    for(TagGroup group : groups) {
      if (group.getPLCType().equals(plc_type) && group.getHost().equals(plc_type.host)) {
        return group;
      }
    }
    TagGroup group = new TagGroup(plc_type.type, plc_type.host);
    groups.add(group);
    return group;
  }

  public static Tag[] getTags() {
    ArrayList<Tag> tags = new ArrayList<>();
    for(TagGroup group : groups) {
      Tag[] gts = group.getTags();
      for(Tag tag : gts) {
        tags.add(tag);
      }
    }
    return tags.toArray(new Tag[0]);
  }

  public static void addTag(Tag tag) {
    tag.setListener(listener);
    getGroup(tag.getPLCID()).addTag(tag);
    synchronized (tagsLock) {
      SQL sql = new SQL();
      sql.connect(derbyURI);
      String query = String.format("insert into tags (host,type,tag,size,color,minvalue,maxvalue,delay) values ('%s','%s','%s','%s',%d,'%s','%s',%d)", tag.plcid.host, tag.plcid.type, tag.tag, tag.size, tag.color, tag.getmin(), tag.getmax(), delay);
      sql.execute(query);
      if (sql.lastException != null) {
        JFLog.log("query=" + query);
        JFLog.log(sql.lastException);
      }
      query = String.format("select id from tags where host='%s' and tag='%s'", tag.plcid.host, tag.tag);
      String id = sql.select1value(query);
      tag.setData("id", JF.atoi(id));
      sql.close();
      restart(false);
    }
  }

  public static boolean exists(String host, String tag) {
    Tag[] list = getTags();
    for(int a=0;a<list.length;a++) {
      Tag t = list[a];
      if (t.plcid.host.equals(host) && t.tag.equals(tag)) return true;
    }
    return false;
  }
  public static void removeTag(Tag tag) {
    getGroup(tag.getPLCID()).removeTag(tag);
    synchronized (tagsLock) {
      SQL sql = new SQL();
      sql.connect(derbyURI);
      String query = String.format("delete from tags where id=%d", tag.getData("id"));
      sql.execute(query);
      query = String.format("delete from history where id=%d", tag.getData("id"));
      sql.execute(query);
      sql.close();
      restart(false);
    }
  }
  public static void restart(boolean first) {
    synchronized(tagsLock) {
      Tag tags[] = getTags();
      if (!first) JFLog.log("Stopping " + tags.length + " tags");
      //stop all groups
      for(TagGroup group : groups) {
        group.stop();
      }
      //start all tags
      JFLog.log("Starting " + tags.length + " tags");
      //start groups
      for(TagGroup group : groups) {
        group.start(delay);
      }
    }
  }
  public static void updateTag(Tag tag) {
    synchronized(tagsLock) {
      restart(false);
    }
  }
  public static void logMsg(String msg) {
    JFLog.log(msg);
  }
  public static void logChange(Tag tag, String value) {
    if (value == null || value.equals("error")) return;
    SQL sql = new SQL();
    sql.connect(derbyURI);
    String query = String.format("insert into history (id, value, when) values (%s,'%s',current_timestamp)", tag.getData("id"), value);
    sql.execute(query);
    if (sql.lastException != null) {
      JFLog.log(sql.lastException);
    }
    sql.close();
  }
  public static String[][] queryHistory(String query) {
    SQL sql = new SQL();
    sql.connect(derbyURI);
    String out[][] = sql.select(query);
    if (sql.lastException != null) {
      JFLog.log(sql.lastException);
    }
    sql.close();
    return out;
  }
  private static void initDB() {
    if (JF.isWindows()) {
      dataPath = System.getenv("ProgramData") + "/jfdataloggerplus";
    } else {
      dataPath = "/var/jfdataloggerplus";
    }
    logsPath = dataPath + "/logs";
    derbyURI = "jdbc:derby:jfdataloggerplus";

    new File(logsPath).mkdirs();
    JFLog.append(logsPath + "/service.log", true);
    System.setProperty("derby.system.home", dataPath);
    if (!new File(dataPath + "/" + databaseName + "/service.properties").exists()) {
      //create database
      createDB();
    } else {
      //update database if required
      SQL sql = new SQL();
      sql.connect(derbyURI);
      String version = sql.select1value("select value from config where id='version'");
      JFLog.log("DB version=" + version);
      if (version.equals("0.0")) {
        //drop old tables - sorry no upgrade
        sql.execute("drop table tags");
        sql.execute("delete from history");
        createDB();
        sql.execute("update config set value='0.1' where id='version'");
      }
      sql.close();
    }
  }
  private static void createDB() {
    SQL sql = new SQL();
    JFLog.log("DB creating...");
    sql.connect(derbyURI + ";create=true");
    //create tables
    sql.execute("create table tags (id int not null generated always as identity (start with 1, increment by 1) primary key, host varchar(64), type varchar(32), tag varchar(128), size varchar(32), color int, minvalue varchar(32), maxvalue varchar(32), delay int, unique (host, tag))");
    sql.execute("create table config (id varchar(32), value varchar(128))");
    sql.execute("create table history (id int, value varchar(128), when timestamp)");
    sql.execute("insert into config (id, value) values ('version', '0.1')");
    sql.close();
  }
  public static void start() {
    //load init tags from database
    initDB();
    SQL sql = new SQL();
    sql.connect(derbyURI);
    String query[][] = sql.select("select id,host,type,tag,size,color,minvalue,maxvalue,delay from tags");
    sql.close();
    if (query == null) return;
    JFLog.log("Loaded " + query.length + " tags");
    for(int a=0;a<query.length;a++) {
      Tag tag = new Tag(new PLCID());
      getGroup(tag.getPLCID()).addTag(tag);
      tag.setListener(listener);
      tag.setData("id", query[a][0]);
      tag.plcid.host = query[a][1];
      tag.plcid.type = query[a][2];
      tag.tag = query[a][3];
      switch (query[a][4]) {
        case "bit": tag.size = TagType.bit; break;
        case "int8": tag.size = TagType.int8; break;
        case "int16": tag.size = TagType.int16; break;
        case "int32": tag.size = TagType.int32; break;
        case "float32": tag.size = TagType.float32; break;
        case "float64": tag.size = TagType.float64; break;
      }
      tag.color = JF.atoi(query[a][5]);
      if (tag.isFloat()) {
        tag.fmin = JF.atof(query[a][6]);
        tag.fmax = JF.atof(query[a][7]);
      } else {
        tag.min = JF.atoi(query[a][6]);
        tag.max = JF.atoi(query[a][7]);
      }
      delay = JF.atoi(query[a][8]);
    }
    restart(true);
  }
  public static void stop() {
    synchronized (tagsLock) {
      for(TagGroup group : groups) {
        group.stop();
      }
      groups.clear();
    }
  }
}
