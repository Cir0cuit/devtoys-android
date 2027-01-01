package com.cir0cuit.devtoys.tools.reference

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.cir0cuit.devtoys.core.designsystem.CodeTextStyle
import com.cir0cuit.devtoys.core.ui.Strings
import com.cir0cuit.devtoys.core.ui.ToolScaffold
import com.cir0cuit.devtoys.core.ui.UiText
import com.cir0cuit.devtoys.core.ui.asString
import com.cir0cuit.devtoys.core.ui.rememberStrings
import com.cir0cuit.devtoys.core.ui.uiText
import com.cir0cuit.devtoys.tools.base.Tool
import com.cir0cuit.devtoys.tools.base.ToolCategory
import com.cir0cuit.devtoys.tools.base.ToolDescriptor
import kotlin.random.Random

internal class Port(val number: Int, val protocol: String, val service: String, val note: UiText) {
    constructor(number: Int, protocol: String, service: String, @StringRes note: Int) : this(number, protocol, service, uiText(note))

    /** For a note that is only the name of a product or protocol. */
    constructor(number: Int, protocol: String, service: String, name: String) : this(number, protocol, service, UiText.Plain(name))
}

private const val TCP = "TCP"
private const val UDP = "UDP"
private const val BOTH = "TCP/UDP"

internal val PORTS = listOf(
    Port(20, TCP, "ftp-data", R.string.port_20_note),
    Port(21, TCP, "ftp", R.string.port_21_note),
    Port(22, TCP, "ssh", R.string.port_22_note),
    Port(23, TCP, "telnet", R.string.port_23_note),
    Port(25, TCP, "smtp", R.string.port_25_note),
    Port(53, BOTH, "dns", R.string.port_53_note),
    Port(67, UDP, "dhcp", R.string.port_67_note),
    Port(68, UDP, "dhcp", R.string.port_68_note),
    Port(69, UDP, "tftp", R.string.port_69_note),
    Port(80, TCP, "http", "HTTP"),
    Port(88, BOTH, "kerberos", R.string.port_88_note),
    Port(102, TCP, "s7", R.string.port_102_note),
    Port(110, TCP, "pop3", R.string.port_110_note),
    Port(111, BOTH, "rpcbind", R.string.port_111_note),
    Port(113, TCP, "ident", R.string.port_113_note),
    Port(119, TCP, "nntp", R.string.port_119_note),
    Port(123, UDP, "ntp", R.string.port_123_note),
    Port(135, TCP, "msrpc", R.string.port_135_note),
    Port(137, UDP, "netbios-ns", R.string.port_137_note),
    Port(138, UDP, "netbios-dgm", R.string.port_138_note),
    Port(139, TCP, "netbios-ssn", R.string.port_139_note),
    Port(143, TCP, "imap", R.string.port_143_note),
    Port(161, UDP, "snmp", R.string.port_161_note),
    Port(162, UDP, "snmptrap", R.string.port_162_note),
    Port(179, TCP, "bgp", R.string.port_179_note),
    Port(389, BOTH, "ldap", R.string.port_389_note),
    Port(427, BOTH, "slp", "Service Location Protocol"),
    Port(443, BOTH, "https", R.string.port_443_note),
    Port(445, TCP, "smb", R.string.port_445_note),
    Port(465, TCP, "smtps", R.string.port_465_note),
    Port(500, UDP, "isakmp", "IPsec IKE"),
    Port(502, TCP, "modbus", "Modbus TCP"),
    Port(514, UDP, "syslog", "Syslog"),
    Port(515, TCP, "lpd", R.string.port_515_note),
    Port(520, UDP, "rip", R.string.port_520_note),
    Port(546, UDP, "dhcpv6-client", R.string.port_546_note),
    Port(547, UDP, "dhcpv6-server", R.string.port_547_note),
    Port(548, TCP, "afp", "Apple Filing Protocol"),
    Port(554, BOTH, "rtsp", R.string.port_554_note),
    Port(587, TCP, "submission", R.string.port_587_note),
    Port(631, BOTH, "ipp", "Internet Printing Protocol, CUPS"),
    Port(636, TCP, "ldaps", R.string.port_636_note),
    Port(853, BOTH, "domain-s", R.string.port_853_note),
    Port(873, TCP, "rsync", R.string.port_873_note),
    Port(989, TCP, "ftps-data", R.string.port_989_note),
    Port(990, TCP, "ftps", R.string.port_990_note),
    Port(993, TCP, "imaps", R.string.port_993_note),
    Port(995, TCP, "pop3s", R.string.port_995_note),
    Port(1080, TCP, "socks", R.string.port_1080_note),
    Port(1099, TCP, "rmiregistry", R.string.port_1099_note),
    Port(1194, UDP, "openvpn", "OpenVPN"),
    Port(1433, TCP, "mssql", "Microsoft SQL Server"),
    Port(1434, UDP, "mssql-browser", "SQL Server Browser"),
    Port(1521, TCP, "oracle", R.string.port_1521_note),
    Port(1701, UDP, "l2tp", R.string.port_1701_note),
    Port(1723, TCP, "pptp", R.string.port_1723_note),
    Port(1812, UDP, "radius", R.string.port_1812_note),
    Port(1813, UDP, "radius-acct", R.string.port_1813_note),
    Port(1883, TCP, "mqtt", "MQTT"),
    Port(1900, UDP, "ssdp", R.string.port_1900_note),
    Port(1935, TCP, "rtmp", R.string.port_1935_note),
    Port(2049, BOTH, "nfs", "Network File System"),
    Port(2181, TCP, "zookeeper", R.string.port_2181_note),
    Port(2222, TCP, "ssh-alt", R.string.port_2222_note),
    Port(2375, TCP, "docker", R.string.port_2375_note),
    Port(2376, TCP, "docker-tls", R.string.port_2376_note),
    Port(2377, TCP, "swarm", R.string.port_2377_note),
    Port(2379, TCP, "etcd", R.string.port_2379_note),
    Port(2380, TCP, "etcd-peer", R.string.port_2380_note),
    Port(3000, TCP, "dev-server", R.string.port_3000_note),
    Port(3100, TCP, "loki", "Grafana Loki"),
    Port(3128, TCP, "squid", R.string.port_3128_note),
    Port(3260, TCP, "iscsi", R.string.port_3260_note),
    Port(3268, TCP, "globalcatalog", R.string.port_3268_note),
    Port(3306, TCP, "mysql", R.string.port_3306_note),
    Port(3389, BOTH, "rdp", R.string.port_3389_note),
    Port(3478, BOTH, "stun", R.string.port_3478_note),
    Port(3690, TCP, "svn", "Subversion"),
    Port(4040, TCP, "spark-ui", R.string.port_4040_note),
    Port(4200, TCP, "angular", R.string.port_4200_note),
    Port(4222, TCP, "nats", R.string.port_4222_note),
    Port(4317, TCP, "otlp-grpc", R.string.port_4317_note),
    Port(4318, TCP, "otlp-http", R.string.port_4318_note),
    Port(4369, TCP, "epmd", R.string.port_4369_note),
    Port(4500, UDP, "ipsec-nat-t", R.string.port_4500_note),
    Port(4789, UDP, "vxlan", R.string.port_4789_note),
    Port(4840, TCP, "opc-ua", R.string.port_4840_note),
    Port(5000, TCP, "dev-server", R.string.port_5000_note),
    Port(5005, TCP, "jdwp", R.string.port_5005_note),
    Port(5037, TCP, "adb-server", R.string.port_5037_note),
    Port(5044, TCP, "beats", R.string.port_5044_note),
    Port(5060, BOTH, "sip", R.string.port_5060_note),
    Port(5061, TCP, "sips", R.string.port_5061_note),
    Port(5173, TCP, "vite", R.string.port_5173_note),
    Port(5222, TCP, "xmpp", R.string.port_5222_note),
    Port(5228, TCP, "fcm", R.string.port_5228_note),
    Port(5353, UDP, "mdns", R.string.port_5353_note),
    Port(5432, TCP, "postgresql", "PostgreSQL"),
    Port(5554, TCP, "emulator-console", R.string.port_5554_note),
    Port(5555, TCP, "adb", R.string.port_5555_note),
    Port(5601, TCP, "kibana", "Kibana"),
    Port(5672, TCP, "amqp", "AMQP, RabbitMQ"),
    Port(5683, UDP, "coap", R.string.port_5683_note),
    Port(5900, TCP, "vnc", R.string.port_5900_note),
    Port(5938, TCP, "teamviewer", "TeamViewer"),
    Port(5984, TCP, "couchdb", "CouchDB"),
    Port(5985, TCP, "winrm", R.string.port_5985_note),
    Port(5986, TCP, "winrm-https", R.string.port_5986_note),
    Port(6000, TCP, "x11", R.string.port_6000_note),
    Port(6006, TCP, "tensorboard", "TensorBoard, Storybook"),
    Port(6379, TCP, "redis", "Redis"),
    Port(6443, TCP, "kube-apiserver", R.string.port_6443_note),
    Port(6667, TCP, "irc", "IRC"),
    Port(6881, BOTH, "bittorrent", "BitTorrent"),
    Port(7000, TCP, "cassandra", R.string.port_7000_note),
    Port(7077, TCP, "spark", R.string.port_7077_note),
    Port(7474, TCP, "neo4j", R.string.port_7474_note),
    Port(7687, TCP, "bolt", R.string.port_7687_note),
    Port(7946, BOTH, "gossip", R.string.port_7946_note),
    Port(8000, TCP, "http-alt", R.string.port_8000_note),
    Port(8009, TCP, "ajp", R.string.port_8009_note),
    Port(8080, TCP, "http-alt", R.string.port_8080_note),
    Port(8081, TCP, "metro", R.string.port_8081_note),
    Port(8086, TCP, "influxdb", R.string.port_8086_note),
    Port(8088, TCP, "yarn", R.string.port_8088_note),
    Port(8096, TCP, "jellyfin", R.string.port_8096_note),
    Port(8125, UDP, "statsd", R.string.port_8125_note),
    Port(8161, TCP, "activemq-web", R.string.port_8161_note),
    Port(8200, TCP, "vault", "HashiCorp Vault"),
    Port(8384, TCP, "syncthing-gui", R.string.port_8384_note),
    Port(8443, TCP, "https-alt", R.string.port_8443_note),
    Port(8472, UDP, "flannel", R.string.port_8472_note),
    Port(8500, TCP, "consul", R.string.port_8500_note),
    Port(8761, TCP, "eureka", "Spring Cloud Eureka"),
    Port(8883, TCP, "mqtts", R.string.port_8883_note),
    Port(8888, TCP, "jupyter", "Jupyter Notebook"),
    Port(9000, TCP, "php-fpm", R.string.port_9000_note),
    Port(9042, TCP, "cql", R.string.port_9042_note),
    Port(9090, TCP, "prometheus", "Prometheus"),
    Port(9092, TCP, "kafka", R.string.port_9092_note),
    Port(9093, TCP, "alertmanager", "Prometheus Alertmanager"),
    Port(9100, TCP, "node-exporter", R.string.port_9100_note),
    Port(9200, TCP, "elasticsearch", R.string.port_9200_note),
    Port(9222, TCP, "devtools", R.string.port_9222_note),
    Port(9229, TCP, "node-inspect", R.string.port_9229_note),
    Port(9300, TCP, "es-transport", R.string.port_9300_note),
    Port(9411, TCP, "zipkin", R.string.port_9411_note),
    Port(9418, TCP, "git", R.string.port_9418_note),
    Port(9870, TCP, "hdfs-ui", R.string.port_9870_note),
    Port(9993, UDP, "zerotier", "ZeroTier"),
    Port(10250, TCP, "kubelet", R.string.port_10250_note),
    Port(11211, BOTH, "memcached", "Memcached"),
    Port(15672, TCP, "rabbitmq-ui", R.string.port_15672_note),
    Port(16686, TCP, "jaeger-ui", R.string.port_16686_note),
    Port(19132, UDP, "minecraft-be", R.string.port_19132_note),
    Port(20000, TCP, "dnp3", "DNP3 SCADA"),
    Port(22000, BOTH, "syncthing", R.string.port_22000_note),
    Port(24224, TCP, "fluentd", R.string.port_24224_note),
    Port(25565, TCP, "minecraft", R.string.port_25565_note),
    Port(27017, TCP, "mongodb", "MongoDB"),
    Port(32400, TCP, "plex", "Plex Media Server"),
    Port(41641, UDP, "tailscale", R.string.port_41641_note),
    Port(44818, TCP, "ethernet-ip", R.string.port_44818_note),
    Port(47808, UDP, "bacnet", R.string.port_47808_note),
    Port(50051, TCP, "grpc", R.string.port_50051_note),
    Port(51820, UDP, "wireguard", R.string.port_51820_note),
    Port(61616, TCP, "activemq", "ActiveMQ OpenWire")
)

internal fun filterPorts(query: String, strings: Strings): List<Port> {
    val q = query.trim()
    if (q.isEmpty()) return PORTS
    return PORTS.filter {
        it.number.toString().startsWith(q) || it.service.contains(q, true) || it.note.get(strings).contains(q, true) || it.protocol.contains(q, true)
    }
}

private val LISTED_PORTS = PORTS.mapTo(HashSet()) { it.number }

/** A port in the dynamic range 49152-65535 that is not in the list above. */
internal fun randomFreePort(random: Random = Random.Default): Int {
    while (true) {
        val port = random.nextInt(49152, 65536)
        if (port !in LISTED_PORTS) return port
    }
}

@StringRes
private fun portRange(port: Int): Int = when {
    port < 1024 -> R.string.port_range_system
    port < 49152 -> R.string.port_range_registered
    else -> R.string.port_range_dynamic
}

class PortReferenceTool : Tool {
    override val descriptor = ToolDescriptor(
        "port-reference",
        R.string.port_title,
        R.string.port_description,
        Icons.Default.SettingsEthernet,
        ToolCategory.NETWORK_SYSTEM,
        R.string.port_keywords
    )

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    override fun Content(modifier: Modifier) {
        var query by rememberSaveable { mutableStateOf("") }
        var randomPort by rememberSaveable { mutableStateOf<Int?>(null) }
        val clipboardManager = LocalClipboardManager.current
        val copyPort: (Int) -> Unit = { clipboardManager.setText(AnnotatedString(it.toString())) }
        val strings = rememberStrings()
        val groups = remember(query, strings) { filterPorts(query, strings).groupBy { portRange(it.number) }.toList() }

        ToolScaffold(stringResource(descriptor.title), modifier = modifier, scrollable = false) {
            SearchField(query, { query = it }, stringResource(R.string.port_search_hint))
            FlowRow(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(onClick = { randomPort = randomFreePort() }) { Text(stringResource(R.string.port_random)) }
                randomPort?.let { port ->
                    Row(
                        Modifier.clickable(onClickLabel = stringResource(R.string.port_copy)) { copyPort(port) }.heightIn(min = 48.dp).padding(start = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(port.toString(), style = CodeTextStyle, color = MaterialTheme.colorScheme.primary)
                        CopyIcon()
                    }
                }
            }
            LazyColumn(state = rememberTopListState(query.trim()), modifier = Modifier.fillMaxSize()) {
                if (groups.isEmpty()) {
                    item { EmptyHint(stringResource(R.string.port_no_match, query.trim())) }
                }
                groups.forEach { (range, ports) ->
                    item(key = "range $range") { SectionHeader(stringResource(range), true, onToggle = null) }
                    items(ports, key = { it.number }) { port ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable(onClickLabel = stringResource(R.string.port_copy)) { copyPort(port.number) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                port.number.toString(),
                                style = CodeTextStyle,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.width(codeColumnWidth(5))
                            )
                            Column(Modifier.weight(1f)) {
                                Text("${port.service}  ·  ${port.protocol}", style = MaterialTheme.typography.bodyLarge)
                                Text(port.note.asString(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            CopyIcon()
                        }
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}
