package studyload

import java.time.LocalDate

object Checks {
  private val header = Input.header.mkString(",")
  private val w = Window(LocalDate.parse("2026-12-07"), LocalDate.parse("2026-12-20"), BigDecimal(16))
  private def due(day: Int): LocalDate = LocalDate.of(2026, 12, day)
  private def item(id: String, day: Int, hours: String, priority: Priority = Priority.Medium,
                   status: Status = Status.Open): Task =
    Task(id, "Course", id, due(day), BigDecimal(hours), priority, status)

  def main(args: Array[String]): Unit = {
    val cases = Vector[(String, () => Boolean)](
      "quoted commas, escaped quotes and empty final field" -> (() =>
        Input.fields("A,\"B,C\",\"D\"\"E\",") == Right(Vector("A", "B,C", "D\"E", ""))),
      "malformed quote syntax" -> (() => Vector("\"a", "a\"b", "\"c\"d").forall(Input.fields(_).isLeft)),
      "BOM and blank rows" -> (() =>
        Input.parse(Vector("\ufeff" + header, "", "a,C,T,2026-12-07,2.50,HIGH,Open"))
          .toOption.exists(_.map(_.hours) == Vector(BigDecimal("2.50")))),
      "invalid header and header-only input" -> (() =>
        Input.parse(Vector("id,title")).isLeft && Input.parse(Vector(header)) == Right(Vector.empty)),
      "multiple row errors retain line numbers" -> (() =>
        Input.parse(Vector(header, "", "x,C,T,2026-02-30,1,low,open",
          "y,C,T,2026-12-07,0,low,open")).left.toOption.exists(_.map(_.line) == Vector(3, 4))),
      "duplicate IDs are rejected" -> (() => {
        val row = "abc,C,T,2026-12-07,1,low,open"
        Input.parse(Vector(header, row, row)).left.toOption.exists(_.exists(_.message.contains("duplicate")))
      }),
      "invalid window and limit" -> (() =>
        Input.window("2026-12-20", "2026-12-07", "16").isLeft &&
          Input.window("2026-12-07", "2026-12-20", "0").isLeft),
      "inclusive dates, overdue, later and completed partitions" -> (() => {
        val r = Workload.analyze(Vector(item("a", 6, "3"), item("b", 7, "2"), item("c", 20, "4"),
          item("d", 21, "9"), item("e", 9, "8", status = Status.Done)), w)
        (r.overdue, r.upcoming, r.later, r.completed) == (1, 2, 1, 1) &&
          r.weeks.map(_.hours) == Vector(BigDecimal(2), BigDecimal(4)) &&
          r.queue.map(_.id) == Vector("a", "b", "c")
      }),
      "Monday buckets and strict overload comparison" -> (() => {
        val r = Workload.analyze(Vector(item("a", 7, "10"), item("b", 13, "6"),
          item("c", 14, "16.01")), w)
        r.weeks.map(x => (x.monday, x.hours, x.excess)) ==
          Vector((due(7), BigDecimal(16), BigDecimal(0)), (due(14), BigDecimal("16.01"), BigDecimal("0.01")))
      }),
      "weeks can cross calendar years" -> (() => {
        val newYear = Window(LocalDate.parse("2026-12-28"), LocalDate.parse("2027-01-03"), BigDecimal(16))
        Workload.analyze(Vector(item("a", 30, "3"),
          item("b", 30, "4").copy(due = LocalDate.parse("2027-01-02"))), newYear).weeks ==
          Vector(Week(LocalDate.parse("2026-12-28"), 2, BigDecimal(7), BigDecimal(0)))
      }),
      "busiest day uses combined hours and earliest tie" -> (() => {
        val r = Workload.analyze(Vector(item("a", 10, "3.25"), item("b", 10, "1.75"), item("c", 11, "5")), w)
        r.busiest.contains(Day(due(10), 2, BigDecimal(5)))
      }),
      "queue resolves ties by priority, effort and ID" -> (() => {
        val r = Workload.analyze(Vector(item("z", 10, "9", Priority.Low), item("c", 10, "1", Priority.High),
          item("b", 10, "2", Priority.High), item("a", 10, "2", Priority.High)), w)
        r.queue.map(_.id) == Vector("a", "b", "c", "z")
      }),
      "empty analysis has no busiest day or queue" -> (() => {
        val r = Workload.analyze(Vector.empty, w)
        r.weeks.isEmpty && r.busiest.isEmpty && r.queue.isEmpty
      }),
      "CLI returns a readable validation error without output" -> (() =>
        Main.run(Vector("tasks.csv", "2026-12-07", "2026-12-20", "16"),
          _ => Right(Vector(header, "bad"))).left.toOption.exists(_.contains("tasks.csv:2"))),
      "CLI does not read a file for invalid arguments" -> (() =>
        Main.run(Vector("tasks.csv", "bad", "2026-12-20", "16"),
          _ => throw new AssertionError("unexpected read")).isLeft)
    )
    cases.foreach { case (name, check) =>
      assert(check(), name)
      println(s"PASS | $name")
    }
    println(s"${cases.size} checks passed")
  }
}
