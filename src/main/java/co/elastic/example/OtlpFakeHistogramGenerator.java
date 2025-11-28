package co.elastic.example;

import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.api.metrics.DoubleHistogram;
import io.opentelemetry.exporter.otlp.http.metrics.OtlpHttpMetricExporter;
import io.opentelemetry.sdk.metrics.Aggregation;
import io.opentelemetry.sdk.metrics.InstrumentType;
import io.opentelemetry.sdk.metrics.SdkMeterProvider;
import io.opentelemetry.sdk.metrics.export.AggregationTemporalitySelector;
import io.opentelemetry.sdk.metrics.export.DefaultAggregationSelector;
import io.opentelemetry.sdk.metrics.export.PeriodicMetricReader;

import java.util.Random;
import java.util.concurrent.TimeUnit;


public class OtlpFakeHistogramGenerator {

    private static final AttributeKey<String> INSTANCE_ATTRIB = AttributeKey.stringKey("instance");

    public static void main(String[] args) {

        Random rnd = new Random(42);

        OtlpHttpMetricExporter exporter = OtlpHttpMetricExporter.builder()
                .setEndpoint("http://localhost:9200/_otlp/v1/metrics")
                .setAggregationTemporalitySelector(AggregationTemporalitySelector.deltaPreferred())
                .setDefaultAggregationSelector(DefaultAggregationSelector.getDefault()
                        .with(InstrumentType.HISTOGRAM, Aggregation.base2ExponentialBucketHistogram()))
                .build();

        // We flush ourselves, no need for a periodic flush
        PeriodicMetricReader metricReader = PeriodicMetricReader.builder(exporter)
                .setInterval(10, TimeUnit.DAYS)
                .build();

        // Disable cardinality limit
        SdkMeterProvider meterProvider = SdkMeterProvider.builder()
                .registerMetricReader(metricReader, instrument -> Integer.MAX_VALUE)
                .build();


        DoubleHistogram histogramMetric = meterProvider.get("dummy-metrics").histogramBuilder("my_histogram").build();

        for (int i=0; i<1000; i++) {
            for (int instance = 0; instance < 2_000; instance++) {
                int numSamples = rnd.nextInt(5)+1;
                for (int j = 0; j < numSamples; j++) {
                    histogramMetric.record(
                            rnd.nextDouble() * 10.0,
                            Attributes.of(INSTANCE_ATTRIB, "instance-" + instance)
                    );
                }
            }
            System.out.println("Exporting 2k series");
            metricReader.forceFlush().join(10, TimeUnit.SECONDS);
        }

        metricReader.forceFlush().join(10, TimeUnit.SECONDS);
        meterProvider.close();
        System.out.println("Done!");
    }
}
