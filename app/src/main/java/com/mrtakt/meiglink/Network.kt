package com.mrtakt.meiglink

import android.view.View
import android.widget.AdapterView
import android.widget.Spinner
import org.json.JSONObject
import java.util.Locale

// Kontrol akses, Ethernet, DHCP, UPnP, dan VPN

private val enableDisable = listOf("enable" to "Aktif", "disable" to "Mati")

private fun isIp(value: String): Boolean {
    val parts = value.split(".")
    return parts.size == 4 && parts.all { p -> (p.toIntOrNull() ?: -1) in 0..255 }
}

fun MainActivity.accessPage() {
    val keys = (0..31).map { "rt_fw_host_block_list_$it" }
    read(*keys.toTypedArray()) { d ->
        val rules = keys.map { d.optString(it).split(",") }
        for (rule in rules) {
            if (rule.size < 4) continue
            val (id, mac, name, status) = rule
            val c = card(content)
            heading(c, Glyph.SHIELD, name.replace("&#39;", ",").replace("&amp;", "&"))
            row(c, Glyph.LOCK, "MAC", mac)
            row(c, Glyph.INFO, "Status", if (status == "block") "Diblokir" else "Diizinkan")
            button(c, if (status == "block") "Izinkan" else "Blokir", Palette.accent) {
                val next = if (status == "block") "unblock" else "block"
                val body = JSONObject().put("rt_obj_opt_type", "modify").put("rt_obj_value_info", "$id,$mac,$name,$next")
                save("Ubah aturan ini?", { it.write("router_set_hosts_block_sta_params", body) }) { open(Page.ACCESS) }
            }
            button(c, "Hapus aturan", Palette.bad, Glyph.BLOCK) {
                val body = JSONObject().put("rt_obj_opt_type", "del").put("rt_obj_value_info", id)
                save("Hapus aturan ini?", { it.write("router_set_hosts_block_sta_params", body) }) { open(Page.ACCESS) }
            }
        }
        val c = card(content)
        heading(c, Glyph.PLUS, "Tambah aturan")
        val name = input(c, "Nama perangkat", "")
        val mac = input(c, "Alamat MAC", "")
        button(c, "Blokir perangkat", Palette.accent, Glyph.BLOCK) {
            val title = name.text.toString().trim()
            val address = mac.text.toString().trim().uppercase(Locale.US)
            // posisi baru: sesudah aturan terakhir, atau celah pertama bila sudah di ujung
            val last = rules.indexOfLast { it.size >= 4 }
            val slot = if (last < 31) last + 1 else rules.indexOfFirst { it.size < 4 }
            when {
                title.isEmpty() || title.length > 32 -> toast("Isi nama perangkat (maksimal 32)")
                !isMac(address) -> toast("Format MAC: AA:BB:CC:DD:EE:FF")
                rules.any { it.getOrNull(1).equals(address, true) } -> toast("MAC sudah ada")
                slot < 0 -> toast("Daftar aturan penuh")
                else -> {
                    val safe = title.replace("&", "&amp;").replace(",", "&#39;")
                    val body = JSONObject().put("rt_obj_opt_type", "add")
                        .put("rt_obj_value_info", "$slot,$address,$safe,block")
                    save("Blokir $title?", { it.write("router_set_hosts_block_sta_params", body) }) { open(Page.ACCESS) }
                }
            }
        }
    }
}

fun MainActivity.ethernetPage() {
    read("rt_eth_type", "rt_eth_static_ip", "rt_eth_static_mask", "rt_eth_static_gw", "rt_eth_static_pdns",
        "rt_eth_static_sdns", "rt_eth_pppoe_name", "rt_eth_pppoe_pwd") { d ->
        val c = card(content)
        heading(c, Glyph.DATA, "Mode Ethernet")
        // penjelasan tiap mode mengikuti halaman Ethernet di web admin
        val wanNote = "Catatan: pada mode ini halaman admin tidak bisa dibuka lewat port LAN/WAN. " +
            "Gunakan Wi-Fi bila perlu."
        val info = mapOf(
            "auto" to "Sistem memilih mode sambungan terbaik secara otomatis. (Disarankan)",
            "lan" to "Sistem memakai jaringan seluler untuk tersambung ke internet.",
            "dynamic" to "Sistem mendapatkan alamat IP secara otomatis.",
            "static" to "Sistem memakai alamat IP dari penyedia internet (ISP) Anda.",
            "pppoe" to "Sistem memakai username dan password dari ISP untuk tersambung."
        )
        val mode = choice(c, "Mode sambungan", listOf("auto" to "Otomatis", "dynamic" to "IP dinamis",
            "static" to "IP statis", "pppoe" to "PPPoE", "lan" to "LAN saja"), d.optString("rt_eth_type"))
        val spinner = c.getChildAt(c.childCount - 1) as Spinner
        val description = label(c, "", 14f)
        val note = label(c, wanNote, 12f, Palette.warn)

        val fixed = column()
        c.addView(fixed)
        val ip = input(fixed, "Alamat IP", d.optString("rt_eth_static_ip"))
        val mask = input(fixed, "Subnet mask", d.optString("rt_eth_static_mask"))
        val gateway = input(fixed, "Gateway default", d.optString("rt_eth_static_gw"))
        val dns1 = input(fixed, "Server DNS utama", d.optString("rt_eth_static_pdns"))
        val dns2 = input(fixed, "Server DNS cadangan", d.optString("rt_eth_static_sdns"))

        val account = column()
        c.addView(account)
        val user = input(account, "Username", d.optString("rt_eth_pppoe_name"))
        val pass = input(account, "Password", d.optString("rt_eth_pppoe_pwd"), secret = true)

        // hanya tampilkan isian yang dipakai oleh mode terpilih
        fun show() {
            val selected = mode()
            description.text = info[selected].orEmpty()
            note.visibility = if (selected in listOf("dynamic", "static", "pppoe")) View.VISIBLE else View.GONE
            fixed.visibility = if (selected == "static") View.VISIBLE else View.GONE
            account.visibility = if (selected == "pppoe") View.VISIBLE else View.GONE
        }
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) = show()
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        show()
        button(c, "Terapkan", Palette.accent, Glyph.CHECK) {
            val selected = mode()
            val body = JSONObject().put("rt_eth_type", selected)
            var error: String? = null
            if (selected == "static") {
                val values = listOf(ip, mask, gateway, dns1).map { it.text.toString().trim() }
                if (!values.all { isIp(it) }) error = "Periksa IP, mask, gateway, dan DNS 1"
                body.put("rt_eth_static_ip", values[0]).put("rt_eth_static_mask", values[1])
                    .put("rt_eth_static_gw", values[2]).put("rt_eth_static_pdns", values[3])
                    .put("rt_eth_static_sdns", dns2.text.toString().trim())
            } else if (selected == "pppoe") {
                if (user.text.toString().isBlank() || pass.text.toString().isEmpty()) error = "Isi akun PPPoE"
                body.put("rt_eth_pppoe_name", user.text.toString().trim()).put("rt_eth_pppoe_pwd", pass.text.toString())
            }
            val problem = error
            if (problem != null) toast(problem)
            else save("Ubah mode Ethernet? Koneksi bisa terputus.", { it.write("router_set_ethernet_params", body) })
        }
    }
}

fun MainActivity.dhcpPage() {
    read("rt_dhcp_v4_switch", "rt_dhcp_v4_gw", "rt_dhcp_v4_mask", "rt_dhcp_v4_start", "rt_dhcp_v4_end",
        "rt_dhcp_lease_time", "rt_dhcp_dns_proxy", "rt_dhcp_dns_addr") { d ->
        val c = card(content)
        heading(c, Glyph.GRID, "DHCP & DNS")
        label(c, "Menyimpan halaman ini akan me-restart router.", 13f, Palette.warn)
        val state = choice(c, "Server DHCP", enableDisable, d.optString("rt_dhcp_v4_switch"))
        val gateway = input(c, "Alamat router", d.optString("rt_dhcp_v4_gw"))
        val start = input(c, "IP awal", d.optString("rt_dhcp_v4_start"))
        val end = input(c, "IP akhir", d.optString("rt_dhcp_v4_end"))
        val lease = input(c, "Lama sewa (detik)", d.optString("rt_dhcp_lease_time"), number = true)
        val manual = toggle(c, "DNS manual", d.optString("rt_dhcp_dns_proxy") == "false")
        val addresses = d.optString("rt_dhcp_dns_addr").split(",")
        val dns1 = input(c, "DNS utama", addresses.getOrNull(0).orEmpty())
        val dns2 = input(c, "DNS kedua", addresses.getOrNull(1).orEmpty())
        button(c, "Simpan dan restart", Palette.accent, Glyph.CHECK) {
            val gw = gateway.text.toString().trim()
            val from = start.text.toString().trim()
            val to = end.text.toString().trim()
            val seconds = lease.text.toString().toIntOrNull()
            val first = dns1.text.toString().trim()
            val second = dns2.text.toString().trim()
            fun prefix(a: String) = a.substringBeforeLast('.')
            fun host(a: String) = a.substringAfterLast('.').toInt()
            when {
                !listOf(gw, from, to).all { isIp(it) } -> toast("Alamat IP tidak valid")
                prefix(gw) != prefix(from) || prefix(gw) != prefix(to) || host(from) > host(to) ||
                    host(gw) in host(from)..host(to) || host(from) == 0 || host(to) == 255 -> toast("Rentang IP tidak valid")
                seconds == null || seconds < 120 -> toast("Lama sewa minimal 120 detik")
                manual.isChecked && (!isIp(first) || (second.isNotEmpty() && !isIp(second))) -> toast("DNS tidak valid")
                else -> {
                    val body = JSONObject().put("rt_dhcp_v4_gw", gw).put("rt_dhcp_v4_start", from)
                        .put("rt_dhcp_v4_end", to).put("rt_dhcp_lease_time", seconds)
                        .put("rt_dhcp_v4_switch", state()).put("rt_dhcp_v4_mask", d.optString("rt_dhcp_v4_mask"))
                        .put("rt_dhcp_dns_proxy", if (manual.isChecked) "false" else "true")
                    if (manual.isChecked) body.put("rt_dhcp_dns_addr", if (second.isEmpty()) first else "$first,$second")
                    save("Simpan dan restart router?", {
                        it.write("router_set_dhcp_params", body)
                        it.write("reboot")
                    })
                }
            }
        }
    }
}

fun MainActivity.upnpPage() {
    read("rt_upnp_switch") { d ->
        val c = card(content)
        heading(c, Glyph.UP, "UPnP")
        val state = choice(c, "UPnP", enableDisable, d.optString("rt_upnp_switch"))
        button(c, "Simpan", Palette.accent, Glyph.CHECK) {
            val body = JSONObject().put("rt_upnp_switch", state())
            save("Simpan UPnP?", { it.write("router_set_upnp_cfg_params", body) })
        }
    }
}

fun MainActivity.vpnPage() {
    read("rt_vpnc_switch", "rt_vpnc_proto_type", "rt_vpnc_enc_switch", "rt_vpnc_default_route",
        "rt_vpnc_username", "rt_vpnc_pwd", "rt_vpnc_server_ip", "rt_vpnc_target_ip", "rt_vpnc_netmask") { d ->
        val c = card(content)
        heading(c, Glyph.LOCK, "Klien VPN")
        val state = choice(c, "VPN", enableDisable, d.optString("rt_vpnc_switch"))
        val type = choice(c, "Protokol", listOf("l2tp" to "L2TP", "pptp" to "PPTP"), d.optString("rt_vpnc_proto_type"))
        val encrypt = choice(c, "Enkripsi (PPTP)", enableDisable, d.optString("rt_vpnc_enc_switch"))
        val route = choice(c, "Semua lalu lintas lewat VPN", enableDisable, d.optString("rt_vpnc_default_route"))
        val server = input(c, "IP server", d.optString("rt_vpnc_server_ip"))
        val user = input(c, "Username", d.optString("rt_vpnc_username"))
        val pass = input(c, "Password", d.optString("rt_vpnc_pwd"), secret = true)
        val target = input(c, "IP/domain tujuan (bila tidak semua)", d.optString("rt_vpnc_target_ip"))
        val netmask = input(c, "Netmask tujuan", d.optString("rt_vpnc_netmask"))
        button(c, "Simpan", Palette.accent, Glyph.CHECK) {
            val address = server.text.toString().trim()
            val on = state() == "enable"
            if (on && (!isIp(address) || user.text.toString().isBlank() || pass.text.toString().isEmpty())) {
                toast("Isi IP server, username, dan password")
            } else {
                val body = JSONObject().put("rt_vpnc_proto_type", type()).put("rt_vpnc_switch", state())
                    .put("rt_vpnc_default_route", route()).put("rt_vpnc_username", user.text.toString().trim())
                    .put("rt_vpnc_server_ip", address).put("rt_vpnc_pwd", pass.text.toString())
                if (type() != "l2tp") body.put("rt_vpnc_enc_switch", encrypt())
                if (route() != "enable") {
                    body.put("rt_vpnc_target_ip", target.text.toString().trim())
                        .put("rt_vpnc_netmask", netmask.text.toString().trim())
                }
                save("Simpan pengaturan VPN?", { it.write("router_set_vpnc_params", body) })
            }
        }
    }
}
