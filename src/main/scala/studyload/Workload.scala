package studyload

import java.time.{DayOfWeek, LocalDate}
import java.time.temporal.TemporalAdjusters
import scala.util.Try

sealed abstract class Priority(val label: String, val rank: Int)
object Priority {
  case object High extends Priority("high", 0)
  case object Medium extends Priority("medium", 1)
  case object Low extends Priority("low", 2)
  val values: Vector[Priority] = Vector(High, Medium, Low)
}

sealed trait Status
object Status {
  case object Open extends Status
  case object Done extends Status
}

final case class Task(
    id: String, course: String, title: String, due: LocalDate,
    hours: BigDecimal, priority: Priority, status: Status
)
final case class Issue(line: Int, message: String)
final case class Window(from: LocalDate, through: LocalDate, limit: BigDecimal)
final case class Week(monday: LocalDate, count: Int, hours: BigDecimal, excess: BigDecimal)
final case class Day(date: LocalDate, count: Int, hours: BigDecimal)
final case class Analysis(
    window: Window, weeks: Vector[Week], busiest: Option[Day], queue: Vector[Task],
    upcoming: Int, overdue: Int, later: Int, completed: Int
)

object Input {
  val header: Vector[String] = Vector("id", "course", "title", "due", "hours", "priority", "status")

  def date(value: String): Option[LocalDate] =
    Option.when(value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))(value)
      .flatMap(v => Try(LocalDate.parse(v)).toOption)

  def hours(value: String): Option[BigDecimal] =
    Option.when(value.matches("[0-9]{1,4}(\\.[0-9]{1,2})?"))(BigDecimal(value))
      .filter(_ > 0)

  private sealed trait FieldState
  private case object Start extends FieldState
  private case object Bare extends FieldState
  private case object Quoted extends FieldState
  private case object Closed extends FieldState

  // One physical line per record. Preserve commas and doubled quotes in quoted fields.
  def fields(line: String): Either[String, Vector[String]] = {
    @scala.annotation.tailrec
    def read(index: Int, state: FieldState, current: String,
             fields: Vector[String]): Either[String, Vector[String]] = {
      if (index == line.length) {
        if (state == Quoted) Left("unclosed quoted field") else Right(fields :+ current)
      } else {
        val c = line(index)
        state match {
          case Start if c == '"' => read(index + 1, Quoted, current, fields)
          case Start if c == ',' => read(index + 1, Start, "", fields :+ current)
          case Start => read(index + 1, Bare, c.toString, fields)
          case Bare if c == ',' => read(index + 1, Start, "", fields :+ current)
          case Bare if c == '"' => Left("unexpected quote inside an unquoted field")
          case Bare => read(index + 1, Bare, current + c, fields)
          case Quoted if c == '"' => read(index + 1, Closed, current, fields)
          case Quoted => read(index + 1, Quoted, current + c, fields)
          case Closed if c == '"' => read(index + 1, Quoted, current + c, fields)
          case Closed if c == ',' => read(index + 1, Start, "", fields :+ current)
          case Closed => Left("expected a comma or end of line after a quoted field")
        }
      }
    }
    read(0, Start, "", Vector.empty)
  }

  private def task(line: String): Either[String, Task] =
    fields(line).map(_.map(_.trim)).flatMap {
      case Vector(id, course, title, due, estimate, priority, status) =>
        for {
          _ <- Either.cond(id.matches("[A-Za-z0-9_-]+"), (),
            "id must contain only letters, digits, hyphens or underscores")
          _ <- Either.cond(course.nonEmpty && title.nonEmpty, (), "course and title are required")
          dueDate <- date(due).toRight("due must be a valid YYYY-MM-DD date")
          effort <- hours(estimate).toRight("hours must be positive with up to two decimals")
          rank <- Priority.values.find(_.label.equalsIgnoreCase(priority))
            .toRight("priority must be high, medium or low")
          taskStatus <- status.toLowerCase(java.util.Locale.ROOT) match {
            case "open" => Right(Status.Open)
            case "done" => Right(Status.Done)
            case _ => Left("status must be open or done")
          }
        } yield Task(id, course, title, dueDate, effort, rank, taskStatus)
      case _ => Left(s"expected ${header.size} fields")
    }

  def parse(lines: Vector[String]): Either[Vector[Issue], Vector[Task]] = {
    val numbered = lines.map(_.stripSuffix("\r")).zipWithIndex.map { case (s, i) =>
      (if (i == 0) s.stripPrefix("\ufeff") else s, i + 1)
    }.filterNot(_._1.isBlank)
    numbered.headOption match {
      case None => Left(Vector(Issue(1, "missing CSV header")))
      case Some((line, n)) if fields(line).map(_.map(_.trim)) != Right(header) =>
        Left(Vector(Issue(n, s"expected header: ${header.mkString(",")}")))
      case Some(_) =>
        val (tasks, issues, _) = numbered.tail.foldLeft(
          (Vector.empty[Task], Vector.empty[Issue], Set.empty[String])
        ) { case ((valid, errors, ids), (line, n)) =>
          task(line) match {
            case Right(t) if ids(t.id) =>
              (valid, errors :+ Issue(n, s"duplicate id '${t.id}'"), ids)
            case Right(t) => (valid :+ t, errors, ids + t.id)
            case Left(error) => (valid, errors :+ Issue(n, error), ids)
          }
        }
        if (issues.isEmpty) Right(tasks) else Left(issues)
    }
  }

  def window(from: String, through: String, limit: String): Either[String, Window] =
    for {
      start <- date(from).toRight("START must be a valid YYYY-MM-DD date")
      end <- date(through).toRight("END must be a valid YYYY-MM-DD date")
      _ <- Either.cond(!end.isBefore(start), (), "END must be on or after START")
      capacity <- hours(limit).toRight("WEEKLY_LIMIT must be positive with up to two decimals")
    } yield Window(start, end, capacity)
}

object Workload {
  private def total(tasks: Vector[Task]): BigDecimal =
    tasks.foldLeft(BigDecimal(0))((sum, task) => sum + task.hours)

  def analyze(tasks: Vector[Task], window: Window): Analysis = {
    val (done, open) = tasks.partition(_.status == Status.Done)
    val (overdue, fromStart) = open.partition(_.due.isBefore(window.from))
    val (upcoming, later) = fromStart.partition(t => !t.due.isAfter(window.through))
    val weeks = upcoming.groupBy(_.due.`with`(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)))
      .toVector.sortBy(_._1.toEpochDay).map { case (monday, items) =>
        val effort = total(items)
        Week(monday, items.size, effort, (effort - window.limit).max(BigDecimal(0)))
      }
    val busiest = upcoming.groupBy(_.due).iterator.map { case (day, items) =>
      Day(day, items.size, total(items))
    }.toVector.sortBy(day => (-day.hours, day.date.toEpochDay)).headOption
    val queue = (overdue ++ upcoming).sortBy(t => (t.due.toEpochDay, t.priority.rank, -t.hours, t.id))
    Analysis(window, weeks, busiest, queue, upcoming.size, overdue.size, later.size, done.size)
  }

  private def formatHours(hours: BigDecimal): String = s"${hours.bigDecimal.stripTrailingZeros.toPlainString} h"

  def render(result: Analysis): Vector[String] = {
    val w = result.window
    val overview = Vector(
      "STUDYLOAD | Study Workload Analyzer",
      s"Window: ${w.from} through ${w.through} (inclusive)",
      s"Weekly limit: ${formatHours(w.limit)}",
      s"Upcoming: ${result.upcoming} | Overdue: ${result.overdue} | Later: ${result.later} | Completed: ${result.completed}",
      "", "WEEKLY LOAD (hours grouped by due date)"
    )
    val weeks = result.weeks.map { week =>
      val flag = if (week.excess > 0) s"OVER BY ${formatHours(week.excess)}" else "within limit"
      s"${week.monday} | ${week.count} task(s) | ${formatHours(week.hours)} | $flag"
    }
    val day = result.busiest.map(d => s"${d.date} | ${d.count} task(s) | ${formatHours(d.hours)}")
    val queue = result.queue.map { t =>
      val flag = if (t.due.isBefore(w.from)) " | OVERDUE" else ""
      s"${t.due} | ${t.priority.label} | ${formatHours(t.hours)} | ${t.course} | ${t.title}$flag"
    }
    overview ++ (if (weeks.isEmpty) Vector("No open tasks in the window.") else weeks) ++
      Vector("", "BUSIEST DUE DATE", day.getOrElse("None in the window."), "", "TASK QUEUE") ++
      (if (queue.isEmpty) Vector("No open tasks due by the end date.") else queue)
  }
}
