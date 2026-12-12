import java.util.Arrays;

// Initial vertical slice. Execute with: java prototype/QuickSpectrum.java
class QuickSpectrum {
    public static void main(String[] args) {
        double[] referenceFlux = {8, 4, 6};
        Arrays.sort(referenceFlux);
        double scale = referenceFlux[1];
        double[] flux = {3, 6, 9};
        double[] error = {0.5, 1, 1.5};
        double[] snr = new double[flux.length];
        for (int i = 0; i < flux.length; i++) {
            flux[i] /= scale;
            error[i] /= scale;
            snr[i] = flux[i] / error[i];
        }
        Arrays.sort(snr);
        System.out.println("scale=" + scale + " medianSNR=" + snr[1] + " passes=" + (snr[1] > 3));
    }
}
