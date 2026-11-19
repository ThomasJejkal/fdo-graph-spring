package edu.kit.datamanager.fdograph.ingest;

import java.util.List;

import edu.kit.datamanager.fdograph.ingest.pipeline.IngestService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * The command line: {@code [clear] [fdos] [mappings] [--scale=N]}. Without a target both
 * {@code fdos} and {@code mappings} run; {@code clear} drops the database first (destructive!), but only works
 * for enterprise version and Neo4j Desktop, which also includes the enterprise version.
 * {@code [--scale=N]} is only relevant for testing, as it will scale up the ingested contents by the provided factor.
 */
@Component
@ConditionalOnProperty(name = "fdograph.ingest.runner", havingValue = "true", matchIfMissing = true)
public class IngestRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(IngestRunner.class);

    private final IngestService ingest;

    public IngestRunner(IngestService ingest) {
        this.ingest = ingest;
    }

    @Override
    public void run(ApplicationArguments args) {
        //check for targets, i.e., CL options of ingest steps to apply
        List<String> targets = args.getNonOptionArgs().isEmpty() ? IngestService.DEFAULT_TARGETS : args.getNonOptionArgs();
        for (String target : targets) {
            if (!IngestService.TARGETS.contains(target)) {
                throw new IllegalArgumentException("Unknown target '%s', use any of %s".formatted(
                        target, IngestService.TARGETS.stream().sorted().toList()));
            }
        }

        //check scaling factor, i.e., for corpus extension (testing only!)
        var scales = args.getOptionValues("scale");
        int scale = scales == null || scales.isEmpty() ? 1 : Integer.parseInt(scales.getFirst());
        if (scale < 1) {
            throw new IllegalArgumentException("--scale must be at least 1");
        }else if(scale > 1){
            log.warn("Scale is set to {}. This is only recommended for testing scenarios!", scale);
        }

        log.info("Ingesting {} at scale {}", targets, scale);
        ingest.run(targets, scale);
    }
}