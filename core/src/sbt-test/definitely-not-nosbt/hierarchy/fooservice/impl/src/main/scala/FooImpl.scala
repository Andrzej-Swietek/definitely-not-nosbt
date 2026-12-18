package fooservice.impl

object FooImpl extends fooservice.api.FooGreeter:
  def greet(name: String): String = s"${commons.db.Db.greeting}, $name"
