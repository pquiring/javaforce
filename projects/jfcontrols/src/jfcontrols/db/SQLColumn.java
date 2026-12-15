package jfcontrols.db;

import java.io.Serializable;

/** SQLColumn.
 *
 * @author pquiring
 */

public class SQLColumn implements Serializable {
  public static final long serialVersionUID = 1L;

  public int id;
  public String name;  //column name
  public int type;  //0=PLC tag 1=SQL Expression
  public int cid;  //controller
  public String tag;  //PLC tag

  public static final int TYPE_PLC = 0;
  public static final int TYPE_EXPRESSION = 1;
}
