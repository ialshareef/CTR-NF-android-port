package android.net;
public class ConnectivityManager {
    public static volatile java.net.InetAddress address; // null: no Wi-Fi
    private static final Network one = new Network();
    public Network[] getAllNetworks() { return address == null ? new Network[0] : new Network[] {one}; }
    public Network getActiveNetwork() { return one; }
    public NetworkCapabilities getNetworkCapabilities(Network n) { return new NetworkCapabilities(); }
    public LinkProperties getLinkProperties(Network n) { return new LinkProperties(); }
}
