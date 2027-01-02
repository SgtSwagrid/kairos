package com.alecdorrington.server
package services

import cats.effect.IO
import cats.effect.std.Dispatcher
import com.alecdorrington.server.config.Env
import sttp.tapir.server.metrics.prometheus.PrometheusMetrics
import sttp.tapir.server.netty.cats.NettyCatsServerOptions
import sttp.tapir.swagger.bundle.SwaggerInterpreter

/**
  * Everything this server serves, gathered from its services.
  *
  * Documentation and metrics are assembled here, once, across every service.
  * Both are served from a fixed path, and the metrics registry rejects the same
  * metric being registered twice, so neither can belong to an individual
  * service.
  *
  * The documentation and the metrics are for development only. In production,
  * anybody who can reach the website could read them.
  */
object Assembly:

  /**
    * The endpoints to serve.
    *
    * @param services
    *   Every service whose endpoints should be served.
    *
    * @return
    *   Every service's endpoints, each grouped under its service's name,
    *   followed in development mode by documentation and metrics covering all
    *   of them.
    */
  def endpoints(services: List[Service]): List[Service.Endpoint] =
    val api = services.flatMap: service =>
      service.api.map(_.tag(service.serviceName))
    api ++ documentation(api) ++
      Option.when(Env.devMode)(metrics.metricsEndpoint)

  /**
    * The options to start the server with.
    *
    * @param dispatcher
    *   The dispatcher that the server runs its effects with.
    *
    * @return
    *   Options under which, in development mode, every request is counted for
    *   the metrics.
    */
  def options(dispatcher: Dispatcher[IO]): NettyCatsServerOptions[IO] =
    val interceptors =
      NettyCatsServerOptions.customiseInterceptors[IO](dispatcher)
    if Env.devMode then
      interceptors.metricsInterceptor(metrics.metricsInterceptor()).options
    else interceptors.options

  /**
    * Endpoints used to browse API documentation, generated from the spec using
    * [Swagger](https://swagger.io/).
    *
    * @note
    *   Only available in development mode.
    *
    * @param api
    *   Every endpoint to document.
    *
    * @return
    *   The endpoints serving the documentation.
    */
  private def documentation
    (api: List[Service.Endpoint])
    : List[Service.Endpoint] =
    if !Env.devMode then List.empty
    else SwaggerInterpreter().fromServerEndpoints(api, Env.name, Env.version)

  /**
    * The metrics of the requests this application serves, in a format that can
    * be scraped by [Prometheus](https://prometheus.io/).
    *
    * @note
    *   Only gathered in development mode.
    */
  private lazy val metrics: PrometheusMetrics[IO] =
    PrometheusMetrics.default[IO]()
