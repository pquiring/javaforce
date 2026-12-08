package jfcontrols.db;

import java.util.*;

/** TransactionRow.
 *
 * @author pquiring
 */

public class TransactionRow extends javaforce.db.Row {
  public static final long serialVersionUID = 1L;
  public String name;
  public int sql;
  public String table;
  public int hours, mins, secs;  //insert interval
  public ArrayList<SQLColumn> cols = new ArrayList<>();

  public String getInterval() {
    return String.format("%2d:%2d:%2d", hours, mins, secs);
  }
  public void setInterval(String interval) {
    String[] parts = interval.split("[:]");
    int count = parts.length;
    if (parts.length > 2) {
      hours = Integer.valueOf(parts[count-3]);
    } else {
      hours = 0;
    }
    if (parts.length > 1) {
      mins = Integer.valueOf(parts[count-2]);
    } else {
      mins = 0;
    }
    secs = Integer.valueOf(parts[count-1]);
  }

  public int getIntervalSeconds() {
    int total = 0;
    total += hours * 60 * 60;
    total += mins * 60;
    total += secs;
    return total;
  }
}
