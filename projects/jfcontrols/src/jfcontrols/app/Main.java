package jfcontrols.app;

/** jfControls : Main
 *
 * @author pquiring
 */

import java.io.*;

import javaforce.*;
import javaforce.awt.*;
import javaforce.service.*;
import javaforce.webui.*;

import jfcontrols.api.*;
import jfcontrols.panels.*;
import jfcontrols.functions.*;
import jfcontrols.db.*;
import jfcontrols.tags.*;
import jfcontrols.sql.*;

public class Main implements WebUIHandler {

  public static String version = "0.10";
  public static ClassLoader loader;
  public static boolean debug = false;
  public static boolean debug_scantime = false;
  public static String msgs = "";
  public static WebUIServer server;
  public static WebServerRedir redirService;
  public static KeyMgmt keys;

  public static void serviceStart(String[] args) {
    if (args != null && args.length > 0) {
      for(int a=0;a<args.length;a++) {
        if (args[a].equals("debug")) {
          debug = true;
        }
        if (args[a].equals("scantime")) {
          debug_scantime = true;
        }
      }
    }
//    if (debug) SQL.debug = true;
    try { Paths.init(); } catch (Exception e) {JFLog.log(e);}
    //start database
    try { Database.start(); } catch (Exception e) {JFLog.log(e);}
    //start tags server
    try { TagsService.main(); } catch (Exception e) {JFLog.log(e);}
    //start logic server
    try { FunctionService.main(); } catch (Exception e) {JFLog.log(e);}
    //start api server
    try { APIService.main(); } catch (Exception e) {JFLog.log(e);}
    //start OPC UA server
    try { OPCUAService.start(); } catch (Exception e) {JFLog.log(e);}
    //start Transactions
    try { Transactions.start(); } catch (Exception e) {JFLog.log(e);}
    //init https keys
    try { initSecureWebKeys(); } catch (Exception e) {JFLog.log(e);}
    //start webui server
    server = new WebUIServer();
    server.start(new Main(), 443, keys);
    //start redir service
    redirService = new WebServerRedir();
    redirService.start(80, 443);
  }

  public static void serviceStop() {
    stop();
//    Database.stop();
    loader = null;
    System.gc();
    if (server != null) {
      server.stop();
      server = null;
    }
    if (redirService != null) {
      redirService.stop();
      redirService = null;
    }
  }

  private static void initSecureWebKeys() {
    String keyfile = Paths.dataPath + "/jfcontrols.key";
    String password = "password";
    KeyParams params = new KeyParams();
    params.dname = "CN=jfcontrols.sourceforge.net, O=server, OU=webserver, C=CA";;
    if (new File(keyfile).exists()) {
      //load existing keys
      keys = new KeyMgmt();
      try {
        FileInputStream fis = new FileInputStream(keyfile);
        keys.open(fis, password);
        fis.close();
      } catch (Exception e) {
        if (!keys.isValid()) {
          //generate random keys
          keys = KeyMgmt.create(keyfile, password, "webserver", params, password);
        }
        JFLog.log(e);
      }
    } else {
      //generate random keys
      keys = KeyMgmt.create(keyfile, password, "webserver", params, password);
    }
  }

  public Panel getPanel(String name, HTTP.Parameters params, WebUIClient client) {
    System.out.println("getRootPanel()");
    client.setProperty("xref", -1);
    client.setProperty("audio-init", 0);
    if (debug) {
      client.setProperty("user", "admin");
    }
    client.setTitle("jfControls");
    return Panels.getPanel("usr_Main", client);
  }

  public byte[] getResource(String url, HTTP.Parameters params, WebRequest request, WebResponse res) {
    System.out.println("getResource(" + url + ")");
    // url = /user/hash/id/counter
    String f[] = url.split("/");
    //empty = f[0];
    //user = f[1];
    String hash = f[2];
    String id = f[3];
    WebUIClient client = server.getClient(hash);
    if (client == null) {
      JFLog.log("Error:Main.getResources():client==null");
    }
    JFImage img = VisionSystem.generateImage(client);
    ByteArrayOutputStream baos = new ByteArrayOutputStream();
    img.savePNG(baos);
    return baos.toByteArray();
  }

  public void clientConnected(WebUIClient client) {
    ClientContext context = new ClientContext(client);
    client.setProperty("context", context);
    context.start();
  }

  public void clientDisconnected(WebUIClient client) {
    ClientContext context = (ClientContext)client.getProperty("context");
    if (context != null) {
      context.cancel();
    }
    client.setProperty("context", null);
  }

  public static void start() {
    JFLog.log("Restarting all services...");
    Database.start();
    TagsService.main();
    FunctionService.main();
    OPCUAService.start();
  }

  public static void restart() {
    stop();
    start();
  }

  public static void stop() {
    JFLog.log("Stopping all services...");
    FunctionService.cancel();
    TagsService.cancel();
    Database.stop();
    OPCUAService.stop();
    System.gc();
  }

  /** Adds error message shown in config (restart is needed to clear them) */
  public static void addMessage(String msg) {
    msgs += msg;
    msgs += "\r\n";
  }

  public static void trace() {
    try { throw new Exception(); } catch (Exception e) { JFLog.log(e); }
  }

  public static void main(String[] args) {
    serviceStart(args);
  }
}
