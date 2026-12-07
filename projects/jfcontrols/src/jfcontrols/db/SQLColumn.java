package jfcontrols.db;

import java.io.Serializable;

/** SQLColumn.
 *
 * @author pquiring
 */

public class SQLColumn implements Serializable {
  public static final long serialVersionUID = 1L;

  public int id;
  public String name;
  public String tag;
}
