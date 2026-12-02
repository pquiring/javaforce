package javaforce.service;

import java.io.*;
import java.util.*;

import javaforce.*;
import javaforce.bus.*;

/** SMTP Relay Server.
 *
 * Logs into POP3 service periodically and re-sends all messages to another SMTP service.
 *
 * Typical usage:
 *   Install SMTP/POP3 service in insecure network configured in digest mode.
 *   Install SMTPRelay service in secure network and relay messages from insecure network to corporate SMTP service.
 *
 * @author pquiring
 */

public class SMTPRelayServer extends ConfigServlet {

  private Server server;
  private String pop3_host;
  private int pop3_port;
  private boolean pop3_secure;
  private String pop3_user;  //login name (required)
  private String pop3_pass;  //login pass (required)

  private String smtp_host;
  private int smtp_port;
  private boolean smtp_secure;
  private String smtp_user;  //login name (optional)
  private String smtp_pass;  //login pass (optional)
  private String smtp_from;  //override 'from' email (optional)

  private ArrayList<String> to_filters = new ArrayList<>();

  private boolean keepalive = false;  //keep POP3 connection active
  private long interval = 15;  //how often (minutes) to check for new messages

  private POP3 pop3;

  private static boolean debug = false;

  public final static String serviceBus = "javaforce.jfsmtprelay";

  public String getAppName() {return "SMTPRelay";}

  public String getBusName() {return serviceBus;}

  public String getHelpURL() {return "https://pquiring.github.io/javaforce//projects/jfsmtprelay-server/docs/help.html";}

  public String getKeyFilename() {return null;}

  public static String getConfigFile() {
    return JF.getConfigPath() + "/jfsmtprelay.cfg";
  }

  public static String getLogFile() {
    return JF.getLogPath() + "/jfsmtprelay.log";
  }

  private class Server extends Thread {
    public boolean active;
    public void run() {
      JFLog.append(JF.getLogPath() + "/jfsmtprelay.log", true);
      JFLog.setRetention(30);
      JFLog.log("SMTPRelay : Starting service/" + JF.getVersion());
      try {
        loadConfig();
        busServer = new JBusServer(serviceBus, new JBusMethods());
        busServer.connect();
        active = true;
        while (active) {
          relay();
          for(int a=0;a<interval * 60;a++) {
            if (!active) break;
            JF.sleep(1000);
          }
        }
        if (pop3 != null) {
          pop3.disconnect();
          pop3 = null;
        }
      } catch (Exception e) {
        JFLog.log(e);
      }
    }
  }

  public void start() {
    stop();
    server = new Server();
    server.start();
  }

  public void stop() {
    if (server == null) return;
    server.active = false;
    if (busServer != null) {
      busServer.disconnect();
      busServer = null;
    }
    server = null;
  }

  private void relay() {
    if (!validConfig()) {
      JFLog.log("Please configure!");
      return;
    }
    SMTP smtp = null;  //client
    try {
      if (debug) JFLog.log("Checking messages...");
      if (pop3 == null) {
        pop3 = new POP3();  //client
        pop3.debug = debug;
        if (debug) JFLog.log("POP3:connecting...");
        if (pop3_secure)
          pop3.connectSSL(pop3_host, pop3_port);
        else
          pop3.connect(pop3_host, pop3_port);
        if (debug) JFLog.log("POP3:auth...");
        if (!pop3.auth(pop3_user, pop3_pass, POP3.AUTH_APOP)) {
          throw new Exception("POP3:auth failed!");
        }
      }
      if (debug) JFLog.log("POP3 listing...");
      POP3.Message[] list = pop3.list();
      if (list == null || list.length == 0) {
        if (!keepalive) {
          pop3.disconnect();
          pop3 = null;
        }
        if (debug) JFLog.log("No messages found");
        return;
      }
      if (debug || list.length > 0) JFLog.log("Found " + list.length + " messages to relay");
      for(POP3.Message em : list) {
        if (debug) JFLog.log("Relay message:" + em.idx + ":size=" + em.size);
        byte[] data = pop3.get(em.idx);
        if (debug) JFLog.log("Message size=" + data.length);
        //decode message and re-send
        boolean relay = true;
        String msg = new String(data);
        String[] lns = msg.split("\r\n");
        String em_from = null;
        ArrayList<String> em_to = new ArrayList<>();
        int idx = 0;
        while (!lns[idx].equals("")) {
          String ln = lns[idx++];
          int sp = ln.indexOf(':');
          if (sp == -1) continue;
          String key = ln.substring(0, sp).toLowerCase();
          switch (key) {
            case "from":
              em_from = getEmail(ln);
              break;
            case "to":
              String to = getEmail(ln);
              if (to_filters.size() > 0) {
                boolean matches = false;
                for(String to_filter : to_filters) {
                  if (to.toLowerCase().matches(to_filter)) {
                    matches = true;
                    break;
                  }
                }
                if (!matches) {
                  relay = false;
                }
              }
              em_to.add(to);
              break;
          }
        }
        if (smtp_from != null) {
          //override from email
          em_from = smtp_from;
        }

        //send email
        if (relay) {
          smtp = new SMTP();  //client
          smtp.debug = debug;
          if (smtp_secure)
            smtp.connectSSL(smtp_host, smtp_port);
          else
            smtp.connect(smtp_host, smtp_port);
          smtp.login();  //HELO
          if (smtp_user != null && smtp_pass != null) {
            if (!smtp.auth(smtp_user, smtp_pass, SMTP.AUTH_LOGIN)) {
              smtp.disconnect();
              throw new Exception("SMTP auth failed!");
            }
          }
          smtp.from(em_from);
          for(String to : em_to) {
            smtp.to(to);
          }
          smtp.data(msg);
          smtp.disconnect();
          smtp = null;
        }
        pop3.delete(em.idx);
      }
      if (!keepalive) {
        pop3.disconnect();
        pop3 = null;
      }
    } catch (Exception e) {
      if (pop3 != null) {
        try {
          pop3.disconnect();
        } catch (Exception e2) {}
        pop3 = null;
      }
      if (smtp != null) {
        try {
          smtp.disconnect();
        } catch (Exception e2) {}
        smtp = null;
      }
      JFLog.log(e);
    }
  }

  private String getEmail(String ln) {
    int i1 = ln.indexOf('<');
    int i2 = ln.indexOf('>');
    if (i1 == -1 || i2 == -1) return ln;
    return ln.substring(i1 + 1, i2);
  }

  enum Section {None, Global};

  private final static String defaultConfig
    = "[global]\n"
    + "#pop3_host=1.2.3.4\n"
    + "#pop3_port=995\n"
    + "#pop3_secure=true #(default = false)\n"
    + "#pop3_user=bob\n"
    + "#pop3_pass=secret\n"
    + "#smtp_host=5.6.7.8\n"
    + "#smtp_port=25\n"
    + "#smtp_secure=false #(default = false)\n"
    + "#smtp_user=bob@example.com #optional\n"
    + "#smtp_pass=secret #optional\n"
    + "#smtp_from=bob@example.com #override from email address (optional)\n"
    + "#to_filter=regexp  #regular expression to email must match (multiple supported) (else msg is discarded)\n"
    + "keepalive=true #keep pop3 connection alive (default = false)\n"
    + "#interval=15 #how often to check for messages (minutes) (default=15)\n"
    ;

  private void loadConfig() {
    JFLog.log("loadConfig");
    Section section = Section.None;
    try {
      BufferedReader br = new BufferedReader(new FileReader(getConfigFile()));
      StringBuilder cfg = new StringBuilder();
      while (true) {
        String ln = br.readLine();
        if (ln == null) break;
        cfg.append(ln);
        cfg.append("\n");
        ln = ln.trim();
        if (ln.startsWith("#")) continue;
        if (ln.length() == 0) continue;
        if (ln.equals("[global]")) {
          section = Section.Global;
          continue;
        }
        int cmt = ln.indexOf('#');
        if (cmt != -1) {
          ln = ln.substring(0, cmt).trim();
        }
        int idx = ln.indexOf("=");
        if (idx == -1) continue;
        String key = ln.substring(0, idx);
        String value = ln.substring(idx + 1);
        switch (section) {
          case None:
          case Global:
            switch (key) {
              //receive config
              case "pop3_host": pop3_host = value; break;
              case "pop3_port": pop3_port = Integer.valueOf(value); break;
              case "pop3_secure": pop3_secure = value.equals("true"); break;
              case "pop3_user": pop3_user = value; break;
              case "pop3_pass": pop3_pass = value; break;

              //send config
              case "smtp_host": smtp_host = value; break;
              case "smtp_port": smtp_port = Integer.valueOf(value); break;
              case "smtp_secure": smtp_secure = value.equals("true"); break;
              case "smtp_user": smtp_user = value; break;
              case "smtp_pass": smtp_pass = value; break;
              case "smtp_from": smtp_from = value; break;

              //msg filtering
              case "to_filter": to_filters.add(value.toLowerCase()); break;

              //service config
              case "keepalive": keepalive = value.equals("true"); break;
              case "interval":
                interval = Integer.valueOf(value);
                if (interval < 1) interval = 1;
                if (interval > 1440) interval = 1440;  //one day
              break;
              case "debug": debug = value.equals("true"); break;
            }
            break;
        }
      }
      br.close();
      config = cfg.toString();
    } catch (FileNotFoundException e) {
      //create default config
      JFLog.log("config not found, creating defaults.");
      try {
        FileOutputStream fos = new FileOutputStream(getConfigFile());
        fos.write(defaultConfig.getBytes());
        fos.close();
        config = defaultConfig;
      } catch (Exception e2) {
        JFLog.log(e2);
      }
    } catch (Exception e) {
      JFLog.log(e);
    }
  }

  public boolean validConfig() {
    if (pop3_host == null) return false;
    if (pop3_user == null) return false;
    if (pop3_pass == null) return false;
    if (smtp_host == null) return false;
    return true;
  }

  public static void serviceStart(String[] args) {
    service = new SMTPRelayServer();
    service.start();
  }

  public static void serviceStop() {
    JFLog.log("SMTPRelay : Stopping service");
    service.stop();
  }

  private static SMTPRelayServer service;

  private JBusServer busServer;
  private String config;

  public static class JBusMethods {
    public String getConfig() {
      return service.config;
    }
    public boolean setConfig(String cfg) {
      //write new file
      JFLog.log("setConfig");
      try {
        FileOutputStream fos = new FileOutputStream(getConfigFile());
        fos.write(cfg.getBytes());
        fos.close();
        return true;
      } catch (Exception e) {
        JFLog.log(e);
        return false;
      }
    }
    public boolean restart() {
      JFLog.log("restart");
      service.stop();
      service = new SMTPRelayServer();
      service.start();
      return true;
    }
    public String getLogFile() {
      return SMTPRelayServer.getLogFile();
    }
  }
}
