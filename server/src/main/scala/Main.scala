package com.alecdorrington.server

import cats.effect.{IO, Resource, ResourceApp}
import cats.effect.std.Dispatcher
import cats.syntax.all.*
import com.alecdorrington.server.config.Env
import com.alecdorrington.server.services.{Assembly, CoreService, PollService}
import com.alecdorrington.server.store.Polls
import sttp.tapir.server.netty.NettySocketConfig
import sttp.tapir.server.netty.cats.NettyCatsServer

object Main extends ResourceApp.Forever:

  /**
    * The main entry point for this application. To run, use "sbt dev".
    *
    * @param args
    *   Unused.
    */
  def run(args: List[String]) =

    for
      polls      <- Resource.eval(Polls.open(Env.dataFile))
      dispatcher <- Dispatcher.parallel[IO]
      configured = NettyCatsServer(Assembly.options(dispatcher))
        .host(Env.host)
        .port(Env.port)
        // A restarted server may bind its port while connections to the one
        // before it are still closing, as they are after a hot reload:
        .modifyConfig(_.socketConfig(
          NettySocketConfig.default.withReuseAddress,
        ))
        .addEndpoints(Assembly.endpoints(List(CoreService, PollService(polls))))
      _ <- Resource.make(configured.start())(_.stop())
      _ <- Resource.eval(IO.println(s"Kairos listening on ${ Env.host }:${ Env
          .port }"))
    yield ()
