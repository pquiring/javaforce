package javaforce.linux.sni;

import javaforce.bus.*;
import javaforce.ipc.*;
import javaforce.*;

/** StatusNotifierItem (WIP).
 *
 * See https://www.freedesktop.org/wiki/Specifications/StatusNotifierItem/StatusNotifierItem/
 *
 * @author pquiring
 */

public class StatusNotifierItem implements InterfaceSelector {
  private JBusServer bus;

  private String dbus_name;
  private String dbus_path;

  private String id;
  private String title;
  private String icon_name;
  private Object[] pixmap;

  private DBusMenu menu = new DBusMenu();

  public boolean init(String dbus_name, String dbus_path, String id, String title, int x, int y, byte[] icon) {
    this.dbus_name = dbus_name;
    this.dbus_path = dbus_path;
    this.id = id;
    this.title = title;
    icon_name = "icon";
    pixmap = new Object[] {x,y,icon};
    bus = new JBusServer(dbus_name, new Properties());
    return false;
  }

  public Object getInterface(String object, String iface) {
    switch (iface) {
      case DBus.DBUS_PROPERTIES: {
        if (object.equals(dbus_path)) {
          return properties;
        }
        if (object.equals(menu.getObjectPath())) {
          return menu.properties;
        }
        JFLog.log("StatusNotifierItem:Unknown object path:" + object);
        return null;
      }
      case DBus.DBUS_MENU: {
        return menu.methods;
      }
    }
    if (iface.equals(dbus_path)) {
      return methods;
    }
    JFLog.log("StatusNotifierItem:Unknown interface:" + iface);
    return null;
  }

  public class Properties {
    public Object Get(String prop) {
      //org.freedesktop.StatusNotifierItem
      switch (prop) {
        case "Category":
          return "ApplicationStatus";
        case "Id":
          return id;
        case "Title":
          return title;
        case "Status":
          return "Active";
        case "WindowId":
          return 0;
        case "IconName":
          return icon_name;
        case "IconPixmap":
          return pixmap;
        case "ItemIsMenu":
          return true;
        case "Menu":
          return menu.getObjectPath();
      }
      return null;
    }
  }

  public Properties properties = new Properties();

  public class Methods {
    public void ContextMenu(int x, int y) {

    }
    public void Activate(int x, int y) {

    }
    public void SecondaryActivate(int x, int y) {

    }
    public void Scroll(int delta, String orientation) {

    }
  }
  public Methods methods = new Methods();

  public class Signals {
    public void NewTitle() {
      bus.signal(dbus_name, dbus_path, "NewTitle");
    }

    public void NewIcon() {
      bus.signal(dbus_name, dbus_path, "NewIcon");
    }

    public void NewAttentionIcon() {
      bus.signal(dbus_name, dbus_path, "NewAttentionIcon");
    }

    public void NewOverlayIcon() {
      bus.signal(dbus_name, dbus_path, "NewOverlayIcon");
    }

    public void NewToolTip() {
      bus.signal(dbus_name, dbus_path, "NewToolTip");
    }

    public void NewStatus() {
      bus.signal(dbus_name, dbus_path, "NewStatus");
    }
  }

  public Signals signals = new Signals();
}
