import java.util.*;

class DiaryPrototype {
  public static void main(String[] args) {
    Map<String, Integer> totals = new HashMap<>();
    for (String item : List.of("Portal 2,45", "Portal 2,15")) {
      String[] fields = item.split(",");
      int minutes = Integer.parseInt(fields[1]);
      if (minutes < 1 || minutes > 1440) throw new IllegalArgumentException("Session length");
      totals.merge(fields[0], minutes, Integer::sum);
    }
    System.out.println(
        "diaryMinutes=" + totals.values().stream().mapToInt(Integer::intValue).sum());
  }
}
