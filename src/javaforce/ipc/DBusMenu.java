package javaforce.ipc;

/** DBusMenu interface (WIP).
 *
 * See https://github.com/gnustep/libs-dbuskit/blob/master/Bundles/DBusMenu/com.canonical.dbusmenu.xml
 *
 * @author pquiring
 */

public class DBusMenu {
  public String getObjectPath() {
    //object path of com.canonical.dbusmenu instance
    return "/dbusmenu";
  }
  public class Properties {
    public Object Get(String prop) {
      switch (prop) {
        case "type":
          return null;
        case "label":
          return null;
        case "enabled":
          return null;
        case "visible":
          return null;
        case "icon-name":
          return null;
        case "icon-data":
          return null;
        case "toggle-type":  //checkmark, radio, null
          return null;
        case "toggle-state":  //on, off, null
          return null;
        case "children-display":  //submenu, null
          return null;
      }
      return null;
    }
  }
  public Properties properties = new Properties();
  public class Methods {
    public void GetLayout() {}
    public void GetGroupProperties() {}
    public void GetProperty() {}
    public void Event() {}
    public void AboutToShow() {}
  }
  public Methods methods = new Methods();
  public class Signals {
    public void ItemsPropertiesUpdated() {}
    public void LayoutUpdated() {}
    public void ItemActivationRequested() {}
  }
  public Signals signals = new Signals();
}
