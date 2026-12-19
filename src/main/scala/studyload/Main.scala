package studyload

import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.{Files, Path}
import scala.jdk.CollectionConverters._
import scala.util.Try

object Main {
  val Usage = "Usage: studyload <tasks.csv> <START> <END> <WEEKLY_LIMIT>"

  def run(args: Vector[String], read: String => Either[String, Vector[String]]): Either[String, Vector[String]] =
    args match {
      case Vector("--help") => Right(Vector(Usage, "Dates: YYYY-MM-DD. Limit: positive hours."))
      case Vector(file, from, through, limit) =>
        for {
          window <- Input.window(from, through, limit)
          lines <- read(file)
          tasks <- Input.parse(lines).left.map(_.map(e => s"$file:${e.line}: ${e.message}").mkString("\n"))
        } yield Workload.render(Workload.analyze(tasks, window))
      case _ => Left(Usage)
    }

  private def readFile(file: String): Either[String, Vector[String]] =
    Try(Files.readAllLines(Path.of(file), UTF_8).asScala.toVector).toEither.left.map { error =>
      s"Cannot read '$file': ${Option(error.getMessage).getOrElse(error.getClass.getSimpleName)}"
    }

  def main(args: Array[String]): Unit =
    run(args.toVector, readFile) match {
      case Right(lines) => lines.foreach(println)
      case Left(message) =>
        Console.err.println(message)
        sys.exit(2)
    }
}
