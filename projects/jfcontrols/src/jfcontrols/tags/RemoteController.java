package jfcontrols.tags;

/** Remote Controller
 *
 * @author pquiring
 */

import java.util.*;

import javaforce.*;
import javaforce.controls.*;

public class RemoteController {
  private int cid;
  private Object lock = new Object();
  private TagGroup group;
  private PLC plc;
  private HashMap<String, TagBase> map = new HashMap<>();
  private int delay;
  private String ip;
  private int controllerType;
  private String name;

  public RemoteController(int cid, int type, String name, String ip, int speed) {
    JFLog.log("RemoteController:" + name);
    this.cid = cid;
    this.controllerType = type;
    if (name == null) {
      name = "PLC_" + ip;
    }
    this.name = name;
    this.ip = ip;
    switch (speed) {
      case 1: delay = 1000; break;
      case 0:  //auto -> 100ms
      case 2: delay = 100; break;
      case 3: delay = 10; break;
    }
    String plc_type = null;
    switch (controllerType) {
      case 0: plc_type = PLCFactory.PLC_JFC; break;
      case 1: plc_type = PLCFactory.PLC_S7; break;
      case 2: plc_type = PLCFactory.PLC_AB; break;
      case 3: plc_type = PLCFactory.PLC_MB; break;
      case 4: plc_type = PLCFactory.PLC_OPCUA; break;
      case 5: plc_type = PLCFactory.PLC_PLC4J; break;
      default: JFLog.log("Error:Controller type unknown:" + controllerType);
    }
    if (cid != 0) {
      group = new TagGroup(plc_type, ip);
      group.start(delay);
      plc = PLCFactory.create(plc_type, ip);
      plc.setHost(ip);
      OPCUAService.addPLC(name, plc, group);
    }
  }

  public void cancel() {
    OPCUAService.removePLC(name);
    synchronized(lock) {
      group.stop();
      plc.disconnect();
      map.clear();
    }
  }

  public TagBase getTag(String name) {
    synchronized(lock) {
      TagBase tag = map.get(name);
      if (tag == null) {
        JFLog.log("Unknown Tag:" + name);
      }
      return tag;
    }
  }

  public void addTag(TagBase tagBase) {
    Tag tag = new Tag();
    tagBase.remoteTag = tag;
    switch (tagBase.type) {
      case TagType.bit: tag.size = TagType.bit; break;
      case TagType.int8: tag.size = TagType.int8; break;
      case TagType.int16: tag.size = TagType.int16; break;
      case TagType.int32: tag.size = TagType.int32; break;
      case TagType.int64: tag.size = TagType.int64; break;
      case TagType.float32: tag.size = TagType.float32; break;
      case TagType.float64: tag.size = TagType.float64; break;
      default: JFLog.log("Error:TagType unknown:" + tagBase.type); return;
    }
    tag.tag = tagBase.name;
    map.put(tagBase.name, tagBase);
    if (ip.length() == 0) return;
    group.addTag(tag);
  }

  public void deleteTag(TagBase tag) {
    map.put(tag.name, null);
    //TODO : delete tag completely
  }

  public TagGroup getGroup() {
    return group;
  }

  public PLC getPLC() {
    return plc;
  }
}
