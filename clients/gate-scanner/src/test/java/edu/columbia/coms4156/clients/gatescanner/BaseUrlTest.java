/* AI Generated (Claude Code, Claude Opus 5.5) - reviewed by Aditya Unnikrishnan. */

package edu.columbia.coms4156.clients.gatescanner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Which service the client calls. Partitions: --base-url given (wins over everything); option
 * missing or blank with TICKETING_BASE_URL set; both missing or blank (the cloud service).
 */
class BaseUrlTest {

  private static final String LOCAL = "http://localhost:8080";
  private static final String OTHER = "https://staging.example.com";

  @Test
  void defaultIsTheDeployedCloudService() {
    assertTrue(GateScannerApp.DEFAULT_BASE_URL.startsWith("https://"));
    assertTrue(GateScannerApp.DEFAULT_BASE_URL.endsWith(".run.app"));
    assertEquals(GateScannerApp.DEFAULT_BASE_URL, GateScannerApp.resolveBaseUrl(null, null));
  }

  @ParameterizedTest(name = "option=[{0}] env=[{1}] -> {2}")
  @CsvSource(
      nullValues = "NULL",
      value = {
        // option given: always used, even when the environment variable is set
        "'" + LOCAL + "', NULL, " + LOCAL,
        "'" + LOCAL + "', '" + OTHER + "', " + LOCAL,
        "'  " + LOCAL + "  ', NULL, " + LOCAL,
        // option missing or blank: the environment variable is used
        "NULL, '" + OTHER + "', " + OTHER,
        "'', '" + OTHER + "', " + OTHER,
        "'   ', '" + OTHER + "', " + OTHER,
      })
  void optionThenEnvironment(String option, String environment, String expected) {
    assertEquals(expected, GateScannerApp.resolveBaseUrl(option, environment));
  }

  @ParameterizedTest(name = "option=[{0}] env=[{1}] -> cloud")
  @CsvSource(nullValues = "NULL", value = {"NULL, NULL", "'', ''", "'  ', NULL", "NULL, '  '"})
  void missingOrBlankValuesFallBackToCloud(String option, String environment) {
    assertEquals(GateScannerApp.DEFAULT_BASE_URL, GateScannerApp.resolveBaseUrl(option, environment));
  }
}
