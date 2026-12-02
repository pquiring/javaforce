/** EditTagPopup
 *
 * @author pquiring
 */

import javaforce.controls.*;
import javaforce.controls.s7.*;
import javaforce.controls.ab.*;
import javaforce.controls.mod.*;
import javaforce.controls.jfc.*;
import javaforce.webui.*;
import javaforce.webui.panel.*;

public class EditTagPopup extends PopupPanel {
  public static int delays[] = new int[] {
    25, 50, 100, 500, 1000, 3000, 5000, 10000, 30000, 60000, 300000
  };
  public static String delays_txt[] = new String[] {
    "25ms", "50ms", "100ms", "500ms", "1s", "3s", "5s", "10s", "30s", "60s", "300s"
  };
  public EditTagPopup(ColorChooserPanel ccp) {
    super("Edit Tag");
    this.ccp = ccp;
    setModal(true);

    Row row;
    Label label;

    row = new Row();
    add(row);
    label = new Label("Type");
    row.add(label);
    type = new ComboBox();
    row.add(type);
    type.add("JFC", "jfControls");
    type.add("S7", "Siemens S7 PLC");
    type.add("AB", "Allen Bradley PLC");
    type.add("MB", "Modbus TCP");

    row = new Row();
    add(row);
    label = new Label("Host");
    row.add(label);
    host = new TextField("");
    row.add(host);

    row = new Row();
    add(row);
    label = new Label("Tag");
    row.add(label);
    tag = new TextField("");
    row.add(tag);

    row = new Row();
    add(row);
    label = new Label("Size");
    row.add(label);
    size = new ComboBox();
    row.add(size);
    size.add("0", "bit");
    size.add("1", "int8");
    size.add("2", "int16");
    size.add("3", "int32");
    size.add("4", "float32");
    size.add("5", "float64");

    row = new Row();
    add(row);
    label = new Label("Speed");
    row.add(label);
    delay = new ComboBox();
    row.add(delay);
    for(int a=0;a<delays.length;a++) {
      delay.add(Integer.toString(delays[a]), delays_txt[a]);
    }

    row = new Row();
    add(row);
    label = new Label("Max");
    row.add(label);
    max = new TextField("");
    row.add(max);

    row = new Row();
    add(row);
    label = new Label("Min");
    row.add(label);
    min = new TextField("");
    row.add(min);

    row = new Row();
    add(row);
    label = new Label("Color");
    row.add(label);
    color = new Button("Select...");
    color.setColor(Color.white);
    row.add(color);

    row = new Row();
    add(row);
    ok = new Button("OK");
    row.add(ok);
    cancel = new Button("Cancel");
    row.add(cancel);

    color.addClickListener((me, c) -> {
      ccp.setValue(rgb);
      ccp.setVisible(true);
    });

    ok.addClickListener((me, c) -> {
      if (!validate()) return;
      setVisible(false);
      action();
    });
    cancel.addClickListener((me, c) -> {
      setVisible(false);
    });
    ccp.addActionListener((c) -> {
      rgb = ccp.getValue();
      color.setBackColor(rgb);
    });
  }
  public ComboBox type;
  public TextField host;
  public TextField tag;
  public ComboBox size;
  public ComboBox delay;
  public TextField max, min;
  public Button color;
  public Button ok, cancel;
  public int rgb;

  public ColorChooserPanel ccp;

  public void editTag(Tag intag) {
    switch (intag.plcid.type) {
      case JFCDriver.name: type.setSelectedIndex(0); break;
      case S7Driver.name: type.setSelectedIndex(1); break;
      case ABDriver.name: type.setSelectedIndex(2); break;
      case ModbusDriver.name: type.setSelectedIndex(3); break;
    }
    host.setText(intag.plcid.host);
    tag.setText(intag.tag);
    size.setSelectedIndex(intag.size - 1);
    for(int a=0;a<delays.length;a++) {
//      if (delays[a] == intag.delay) {delay.setSelectedIndex(a); break;}
    }
    max.setText(Integer.toString(intag.max));
    min.setText(Integer.toString(intag.min));
    rgb = intag.color;
    color.setBackColor(intag.color);
    setVisible(true);
  }
  public void newTag() {
    type.setSelectedIndex(0);
    host.setText("");
    tag.setText("");
    size.setSelectedIndex(0);
    delay.setSelectedIndex(4);  //1s default
    max.setText("1");
    min.setText("0");
    rgb = 0;
    color.setBackColor(Color.black);
    setVisible(true);
  }
  public int str2int(String in) {
    try {
      return Integer.valueOf(in);
    } catch (Exception e) {
      return 0;
    }
  }
  public float str2float(String in) {
    try {
      return Float.valueOf(in);
    } catch (Exception e) {
      return 0;
    }
  }
  public void saveTag(Tag outtag) {
    int ctype = type.getSelectedIndex();
    switch (ctype) {
      case 0: outtag.plcid.type = PLCFactory.PLC_JFC; break;
      case 1: outtag.plcid.type = PLCFactory.PLC_S7; break;
      case 2: outtag.plcid.type = PLCFactory.PLC_AB; break;
      case 3: outtag.plcid.type = PLCFactory.PLC_MB; break;
    }
    outtag.plcid.host = host.getText();
    outtag.tag = tag.getText();
    int ttype = size.getSelectedIndex();
    switch (ttype) {
      case 0: outtag.size = TagType.bit; break;
      case 1: outtag.size = TagType.int8; break;
      case 2: outtag.size = TagType.int16; break;
      case 3: outtag.size = TagType.int32; break;
      case 4: outtag.size = TagType.float32; break;
      case 5: outtag.size = TagType.float64; break;
    }
//    outtag.delay = delays[delay.getSelectedIndex()];
    if (outtag.isFloat()) {
      outtag.fmax = Float.valueOf(max.getText());
      outtag.fmin = Float.valueOf(min.getText());
    } else {
      outtag.max = Integer.valueOf(max.getText());
      outtag.min = Integer.valueOf(min.getText());
    }
    outtag.color = rgb;
  }
  public String getHost() {
    return host.getText();
  }
  public String getTag() {
    return tag.getText();
  }
}
