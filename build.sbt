ThisBuild / scalaVersion := "2.13.16"
ThisBuild / version := "1.0.0"
name := "studyload"
Compile / mainClass := Some("studyload.Main")
scalacOptions ++= Seq("-deprecation", "-feature", "-unchecked", "-Werror")
