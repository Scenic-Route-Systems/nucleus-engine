/*
 * Copyright (c) 2026 Scenic Route Systems LLC. All rights reserved.
 */

package com.impactupgrade.nucleus;

import com.impactupgrade.nucleus.controller.CommunicationController;
import com.impactupgrade.nucleus.controller.CrmController;
import com.impactupgrade.nucleus.controller.DataSyncController;
import com.impactupgrade.nucleus.controller.FactsController;
import com.impactupgrade.nucleus.controller.JobController;
import com.impactupgrade.nucleus.controller.MailchimpController;
import com.impactupgrade.nucleus.controller.MinistryByTextController;
import com.impactupgrade.nucleus.controller.PaymentGatewayController;
import com.impactupgrade.nucleus.controller.SfdcController;
import com.impactupgrade.nucleus.controller.StripeController;
import com.impactupgrade.nucleus.controller.TwilioController;
import com.impactupgrade.nucleus.environment.EnvironmentFactory;
import com.impactupgrade.nucleus.security.SecurityExceptionMapper;
import jakarta.ws.rs.Path;
import org.eclipse.jetty.ee11.servlet.DefaultServlet;
import org.eclipse.jetty.ee11.servlet.ServletContextHandler;
import org.eclipse.jetty.ee11.servlet.ServletHolder;
import org.eclipse.jetty.ee11.servlet.SessionHandler;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.ServerConnector;
import org.eclipse.jetty.server.handler.CrossOriginHandler;
import org.glassfish.jersey.internal.inject.Providers;
import org.glassfish.jersey.media.multipart.MultiPartFeature;
import org.glassfish.jersey.server.ResourceConfig;
import org.glassfish.jersey.servlet.ServletContainer;

import java.util.Set;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class App {

  // $PORT env var provided by Heroku
  private static final int PORT = Integer.parseInt(System.getenv("PORT") != null ? System.getenv("PORT") : "9009");

  // Jersey warns that every controller registered as an instance "will be ignored", but still binds it as a resource:
  // its runtime check looks for the instance's class among resource classes, not resource instances. Controllers are
  // registered as instances so orgs can override them, so drop only that warning, and only for @Path classes.
  // See https://github.com/eclipse-ee4j/jersey/issues/3700
  // Static, since java.util.logging holds loggers weakly and would otherwise discard the filter.
  private static final Logger JERSEY_PROVIDERS_LOGGER = Logger.getLogger(Providers.class.getName());
  private static final Pattern INSTANCE_RESOURCE_WARNING = Pattern.compile(
      "A provider (\\S+) registered in SERVER runtime does not implement any provider interfaces applicable in the SERVER runtime");
  static {
    JERSEY_PROVIDERS_LOGGER.setFilter(record -> !isInstanceResourceWarning(record));
  }

  protected final EnvironmentFactory envFactory;

  public App() {
    this.envFactory = new EnvironmentFactory();
  }

  public App(EnvironmentFactory envFactory) {
    this.envFactory = envFactory;
  }

  private Server server = null;

  public void start() throws Exception {
    server = new Server();

    final ServerConnector httpConnector = new ServerConnector(server);
    httpConnector.setPort(PORT);
    // 5 min timeout due to some SFDC processes taking forever, but ensure this doesn't end up causing mem issues
    httpConnector.setIdleTimeout(5 * 60 * 1000);
    server.addConnector(httpConnector);

    ServletContextHandler context = new ServletContextHandler(ServletContextHandler.SESSIONS);
    context.setContextPath("/");
    context.setSessionHandler(new SessionHandler());

    // CORS, handled in front of the servlet context. Preflight (OPTIONS) requests are answered here and never reach
    // Jersey. Credentials stay disallowed (the default): with any origin allowed, enabling them would let any site
    // make cookie-bearing requests. API auth uses headers instead (Nucleus-Api-Key, Authorization).
    CrossOriginHandler cors = new CrossOriginHandler();
    cors.setAllowedOriginPatterns(Set.of("*"));
    cors.setAllowedMethods(Set.of("GET", "POST", "PUT", "DELETE", "OPTIONS", "HEAD"));
    cors.setAllowedHeaders(Set.of("Accept", "Authorization", "Content-Type", "CSRF-Token", "Nucleus-Api-Key", "Origin",
        "X-Requested-By", "X-Requested-With"));
    cors.setHandler(context);

    // API/REST (Jersey)
    ResourceConfig apiConfig = new ResourceConfig();

    apiConfig.register(new SecurityExceptionMapper());
    apiConfig.register(MultiPartFeature.class);

    apiConfig.register(communicationController());
    apiConfig.register(dataSyncController());
    apiConfig.register(crmController());
    apiConfig.register(factsController());
    apiConfig.register(jobController());
    apiConfig.register(mailchimpController());
    apiConfig.register(ministrybytextController());
    apiConfig.register(paymentGatewayController());
    apiConfig.register(sfdcController());
    apiConfig.register(stripeController());
    apiConfig.register(twilioController());

    registerAPIControllers(apiConfig);

    context.addServlet(new ServletHolder(new ServletContainer(apiConfig)), "/api/*");

    // needed primarily to serve any static content or unique servlets from extension projects
    ServletHolder defaultServlet = new ServletHolder("default", DefaultServlet.class);
    context.addServlet(defaultServlet, "/");

    // Before start: Jetty 12 rejects context changes (ex: setBaseResource) once the context is started.
    registerServlets(context);

    server.setHandler(cors);
    server.start();
  }

  public void stop() throws Exception {
    server.stop();
  }

  private static boolean isInstanceResourceWarning(LogRecord record) {
    if (record.getMessage() == null) {
      return false;
    }

    Matcher matcher = INSTANCE_RESOURCE_WARNING.matcher(record.getMessage());
    if (!matcher.find()) {
      return false;
    }

    try {
      return Class.forName(matcher.group(1)).isAnnotationPresent(Path.class);
    } catch (ClassNotFoundException e) {
      return false;
    }
  }

  /**
   * Allow orgs to add custom Controllers, etc.
   */
  public void registerAPIControllers(ResourceConfig apiConfig) throws Exception {}

  /**
   * Allow orgs to add completely-custom servlets (CXF, etc.)
   */
  public void registerServlets(ServletContextHandler context) throws Exception {}

  // Allow orgs to override specific controllers.
  protected CommunicationController communicationController() { return new CommunicationController(envFactory); }
  protected DataSyncController dataSyncController() { return new DataSyncController(envFactory); }
  protected CrmController crmController() { return new CrmController(envFactory); }
  protected FactsController factsController() { return new FactsController(envFactory); }
  protected JobController jobController() { return new JobController(envFactory); }
  protected MailchimpController mailchimpController() { return new MailchimpController(envFactory); }
  protected MinistryByTextController ministrybytextController() { return new MinistryByTextController(envFactory); }
  protected PaymentGatewayController paymentGatewayController() { return new PaymentGatewayController(envFactory); }
  protected SfdcController sfdcController() { return new SfdcController(envFactory); }
  protected StripeController stripeController() { return new StripeController(envFactory); }
  protected TwilioController twilioController() { return new TwilioController(envFactory); }

  public EnvironmentFactory getEnvironmentFactory() {
    return envFactory;
  }
}
