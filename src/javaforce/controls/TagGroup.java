package javaforce.controls;

import java.util.*;

import javaforce.*;

/** Group of tags that belong to one PLC.
 *
 * @author pquiring
 */

public class TagGroup {
  private PLCID plcid;
  private Object plc_lock = new Object();
  private PLC plc;
  private String plc_type;
  private String host;
  private Object tags_lock = new Object();
  private ArrayList<Tag> tags = new ArrayList<>();
  private int delay;
  private Reader reader;

  private static int read_delay = 5;  //avoid hammering PLC

  private void init(PLCID plcid) {
    this.plcid = plcid;
    this.plc = PLCFactory.create(plcid.type);
    this.plc_type = plcid.type;
    this.host = plcid.host;
  }

  public TagGroup(PLCID plcid) {
    init(plcid);
  }

  public TagGroup(String plc_type, String plc_host) {
    init(new PLCID(plc_type, plc_host));
  }

  public void addTag(Tag tag) {
    synchronized (tags_lock) {
      tags.add(tag);
    }
  }

  public void removeTag(Tag tag) {
    synchronized (tags_lock) {
      tags.remove(tag);
    }
  }

   public void removeTag(String name) {
    synchronized (tags_lock) {
      for(Tag tag : tags) {
        if (tag.tag.equals(name)) {
          tags.remove(tag);
          break;
        }
      }
    }
  }

   public Tag getTag(String name) {
    synchronized (tags_lock) {
      for(Tag tag : tags) {
        if (tag.tag.equals(name)) {
          return tag;
        }
      }
    }
    return null;
   }

  public boolean hasTag(String name) {
    synchronized (tags_lock) {
      for(Tag tag : tags) {
        if (tag.tag.equals(name)) {
          return true;
        }
      }
    }
    return false;
  }

  public PLCID getPLCID() {
    return plcid;
  }

  public byte[] readTag(String tag) {
    byte[] value = null;
    synchronized (plc_lock) {
      plc.connect(host);
      value = plc.readTag(tag);
      plc.disconnect();
    }
    return value;
  }

  public boolean writeTag(String tag, byte[] value) {
    synchronized (plc_lock) {
      plc.connect(host);
      plc.writeTag(tag, value);
      plc.disconnect();
    }
    return true;
  }

  public String getPLCType() {
    return plc_type;
  }

  public String getHost() {
    return host;
  }

  public Tag[] getTags() {
    synchronized (tags_lock) {
      return tags.toArray(new Tag[0]);
    }
  }

  public void setSOCKS(String host) {
    PLCFactory.setSOCKS(host);
  }

  /** Update all tag values.
   *
   * This method will:
   *   - connect to PLC
   *   - read all tag values
   *   - disconnect from PLC
   */
  public boolean update() {
    if (tags.size() == 0) return true;
    synchronized (plc_lock) {
      plc.connect(host);
      Tag[] taglist = getTags();
      for(Tag tag : taglist) {
        tag.read(plc);
        JF.sleep(read_delay);
      }
      plc.disconnect();
    }
    return true;
  }

  /** Update all tag values on a timer.
   * @param delay = timer delay ms between updates (min=25ms max=1min)
   */
  public boolean start(int delay) {
    if (reader != null) return false;
    if (delay < 25) delay = 25;
    if (delay > 60 * 1000) delay = 60 * 1000;
    this.delay = delay;
    reader = new Reader();
    reader.start();
    return true;
  }

  public boolean stop() {
    if (reader == null) return false;
    reader.active = false;
    reader = null;
    return true;
  }

  public boolean isActive() {
    return reader != null;
  }

  /** Returns true if controller is Big Endian byte order. */
  public boolean isBE() {
    return plc.isBE();
  }

  /** Returns true is controller is Little Endian byte order. */
  public boolean isLE() {
    return plc.isLE();
  }

  private class Reader extends Thread {
    public boolean active = true;
    public void run() {
      try {
        while (active) {
          JF.sleep(delay);
          update();
        }
      } catch (Exception e) {
        JFLog.log(e);
      }
    }
  }
}
