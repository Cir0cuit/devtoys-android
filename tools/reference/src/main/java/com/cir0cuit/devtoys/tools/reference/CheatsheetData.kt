package com.cir0cuit.devtoys.tools.reference

import androidx.annotation.StringRes
import com.cir0cuit.devtoys.core.ui.Strings

data class CheatCommand(val title: String, val command: String, val description: String)
/** [id] and [Cheatsheet.id] are stable and unique; the names are translated. */
data class CheatCategory(val id: String, val name: String, val commands: List<CheatCommand>)
data class Cheatsheet(val id: String, val title: String, val categories: List<CheatCategory>)

private fun Strings.command(@StringRes title: Int, command: String, @StringRes note: Int) = CheatCommand(get(title), command, get(note))

/** Every cheatsheet in the language of [strings]. */
internal fun cheatsheets(strings: Strings): List<Cheatsheet> = with(strings) {
    listOf(
        Cheatsheet("git", "Git", listOf(
            CheatCategory("git/basics", get(R.string.cheat_git_basics_category), listOf(
                command(R.string.cheat_git_clone_title, "git clone <url>", R.string.cheat_git_clone_note),
                command(R.string.cheat_git_initialize_title, "git init", R.string.cheat_git_initialize_note),
                command(R.string.cheat_git_add_changes_title, "git add .", R.string.cheat_git_add_changes_note),
                command(R.string.cheat_git_commit_title, "git commit -m \"Message\"", R.string.cheat_git_commit_note),
                command(R.string.cheat_git_status_title, "git status", R.string.cheat_git_status_note),
                command(R.string.cheat_git_log_title, "git log --oneline", R.string.cheat_git_log_note),
                command(R.string.cheat_git_diff_title, "git diff", R.string.cheat_git_diff_note)
            )),
            CheatCategory("git/branching_merging", get(R.string.cheat_git_branching_merging_category), listOf(
                command(R.string.cheat_git_create_branch_title, "git checkout -b <name>", R.string.cheat_git_create_branch_note),
                command(R.string.cheat_git_switch_branch_title, "git checkout <name>", R.string.cheat_git_switch_branch_note),
                command(R.string.cheat_git_list_branches_title, "git branch -a", R.string.cheat_git_list_branches_note),
                command(R.string.cheat_git_merge_title, "git merge <branch>", R.string.cheat_git_merge_note),
                command(R.string.cheat_git_delete_branch_title, "git branch -d <name>", R.string.cheat_git_delete_branch_note)
            )),
            CheatCategory("git/remote", get(R.string.cheat_git_remote_category), listOf(
                command(R.string.cheat_git_add_remote_title, "git remote add origin <url>", R.string.cheat_git_add_remote_note),
                command(R.string.cheat_git_fetch_title, "git fetch", R.string.cheat_git_fetch_note),
                command(R.string.cheat_git_pull_title, "git pull origin <branch>", R.string.cheat_git_pull_note),
                command(R.string.cheat_git_push_title, "git push origin <branch>", R.string.cheat_git_push_note)
            )),
            CheatCategory("git/undoing", get(R.string.cheat_git_undoing_category), listOf(
                command(R.string.cheat_git_soft_reset_title, "git reset --soft HEAD~1", R.string.cheat_git_soft_reset_note),
                command(R.string.cheat_git_hard_reset_title, "git reset --hard HEAD~1", R.string.cheat_git_hard_reset_note),
                command(R.string.cheat_git_revert_title, "git revert <commit>", R.string.cheat_git_revert_note),
                command(R.string.cheat_git_discard_file_title, "git restore <file>", R.string.cheat_git_discard_file_note)
            )),
            CheatCategory("git/stashing", get(R.string.cheat_git_stashing_category), listOf(
                command(R.string.cheat_git_stash_changes_title, "git stash", R.string.cheat_git_stash_changes_note),
                command(R.string.cheat_git_apply_stash_title, "git stash pop", R.string.cheat_git_apply_stash_note),
                command(R.string.cheat_git_list_stashes_title, "git stash list", R.string.cheat_git_list_stashes_note)
            )),
            CheatCategory("git/history_rewriting", get(R.string.cheat_git_history_rewriting_category), listOf(
                command(R.string.cheat_git_amend_last_commit_title, "git commit --amend --no-edit", R.string.cheat_git_amend_last_commit_note),
                command(R.string.cheat_git_interactive_rebase_title, "git rebase -i HEAD~<n>", R.string.cheat_git_interactive_rebase_note),
                command(R.string.cheat_git_rebase_onto_branch_title, "git rebase <branch>", R.string.cheat_git_rebase_onto_branch_note),
                command(R.string.cheat_git_cherry_pick_title, "git cherry-pick <commit>", R.string.cheat_git_cherry_pick_note),
                command(R.string.cheat_git_reflog_title, "git reflog", R.string.cheat_git_reflog_note),
                command(R.string.cheat_git_blame_title, "git blame <file>", R.string.cheat_git_blame_note)
            )),
            CheatCategory("git/bisect", get(R.string.cheat_git_bisect_category), listOf(
                command(R.string.cheat_git_start_bisect_title, "git bisect start <bad> <good>", R.string.cheat_git_start_bisect_note),
                command(R.string.cheat_git_mark_good_bad_title, "git bisect good", R.string.cheat_git_mark_good_bad_note),
                command(R.string.cheat_git_automate_bisect_title, "git bisect run <script>", R.string.cheat_git_automate_bisect_note),
                command(R.string.cheat_git_end_bisect_title, "git bisect reset", R.string.cheat_git_end_bisect_note)
            )),
            CheatCategory("git/tags_worktrees", get(R.string.cheat_git_tags_worktrees_category), listOf(
                command(R.string.cheat_git_annotated_tag_title, "git tag -a <tag> -m \"Message\"", R.string.cheat_git_annotated_tag_note),
                command(R.string.cheat_git_push_tags_title, "git push origin --tags", R.string.cheat_git_push_tags_note),
                command(R.string.cheat_git_delete_remote_tag_title, "git push origin --delete <tag>", R.string.cheat_git_delete_remote_tag_note),
                command(R.string.cheat_git_add_worktree_title, "git worktree add ../<dir> <branch>", R.string.cheat_git_add_worktree_note),
                command(R.string.cheat_git_list_worktrees_title, "git worktree list", R.string.cheat_git_list_worktrees_note),
                command(R.string.cheat_git_remove_worktree_title, "git worktree remove <dir>", R.string.cheat_git_remove_worktree_note)
            )),
        )),
        Cheatsheet("linux", "Linux / Bash", listOf(
            CheatCategory("linux/file_system", get(R.string.cheat_linux_file_system_category), listOf(
                command(R.string.cheat_linux_list_files_title, "ls -lah", R.string.cheat_linux_list_files_note),
                command(R.string.cheat_linux_change_directory_title, "cd /path/to/dir", R.string.cheat_linux_change_directory_note),
                command(R.string.cheat_linux_print_working_directory_title, "pwd", R.string.cheat_linux_print_working_directory_note),
                command(R.string.cheat_linux_make_directory_title, "mkdir -p dir/sub", R.string.cheat_linux_make_directory_note),
                command(R.string.cheat_linux_remove_directory_title, "rm -rf <dir>", R.string.cheat_linux_remove_directory_note),
                command(R.string.cheat_linux_copy_title, "cp -r <src> <dest>", R.string.cheat_linux_copy_note),
                command(R.string.cheat_linux_move_rename_title, "mv <src> <dest>", R.string.cheat_linux_move_rename_note),
                command(R.string.cheat_linux_find_file_title, "find . -name \"*.txt\"", R.string.cheat_linux_find_file_note)
            )),
            CheatCategory("linux/process_management", get(R.string.cheat_linux_process_management_category), listOf(
                command(R.string.cheat_linux_list_processes_title, "ps aux", R.string.cheat_linux_list_processes_note),
                command(R.string.cheat_linux_interactive_monitor_title, "top", R.string.cheat_linux_interactive_monitor_note),
                command(R.string.cheat_linux_kill_by_pid_title, "kill -9 <pid>", R.string.cheat_linux_kill_by_pid_note),
                command(R.string.cheat_linux_kill_by_name_title, "killall <name>", R.string.cheat_linux_kill_by_name_note),
                command(R.string.cheat_linux_background_job_title, "<command> &", R.string.cheat_linux_background_job_note)
            )),
            CheatCategory("linux/networking", get(R.string.cheat_linux_networking_category), listOf(
                command(R.string.cheat_linux_ping_title, "ping <host>", R.string.cheat_linux_ping_note),
                command(R.string.cheat_linux_open_ports_title, "ss -tulpn", R.string.cheat_linux_open_ports_note),
                command(R.string.cheat_linux_download_file_title, "wget <url>", R.string.cheat_linux_download_file_note),
                command(R.string.cheat_linux_http_request_title, "curl -X GET <url>", R.string.cheat_linux_http_request_note)
            )),
            CheatCategory("linux/system_archives", get(R.string.cheat_linux_system_archives_category), listOf(
                command(R.string.cheat_linux_disk_space_title, "df -h", R.string.cheat_linux_disk_space_note),
                command(R.string.cheat_linux_memory_usage_title, "free -m", R.string.cheat_linux_memory_usage_note),
                command(R.string.cheat_linux_create_tarball_title, "tar -czvf archive.tar.gz /dir", R.string.cheat_linux_create_tarball_note),
                command(R.string.cheat_linux_extract_tarball_title, "tar -xzvf archive.tar.gz", R.string.cheat_linux_extract_tarball_note)
            ))
        )),
        Cheatsheet("ssh", "SSH", listOf(
            CheatCategory("ssh/keys", get(R.string.cheat_ssh_keys_category), listOf(
                command(R.string.cheat_ssh_generate_key_title, "ssh-keygen -t ed25519 -C \"<email>\"", R.string.cheat_ssh_generate_key_note),
                command(R.string.cheat_ssh_install_public_key_title, "ssh-copy-id <user>@<host>", R.string.cheat_ssh_install_public_key_note),
                command(R.string.cheat_ssh_add_key_to_agent_title, "ssh-add ~/.ssh/id_ed25519", R.string.cheat_ssh_add_key_to_agent_note),
                command(R.string.cheat_ssh_key_fingerprint_title, "ssh-keygen -lf ~/.ssh/id_ed25519.pub", R.string.cheat_ssh_key_fingerprint_note),
                command(R.string.cheat_ssh_forget_host_key_title, "ssh-keygen -R <host>", R.string.cheat_ssh_forget_host_key_note)
            )),
            CheatCategory("ssh/connecting", get(R.string.cheat_ssh_connecting_category), listOf(
                command(R.string.cheat_ssh_connect_title, "ssh <user>@<host>", R.string.cheat_ssh_connect_note),
                command(R.string.cheat_ssh_custom_port_title, "ssh -p <port> <user>@<host>", R.string.cheat_ssh_custom_port_note),
                command(R.string.cheat_ssh_specific_key_title, "ssh -i <keyfile> <user>@<host>", R.string.cheat_ssh_specific_key_note),
                command(R.string.cheat_ssh_jump_host_title, "ssh -J <jump> <user>@<host>", R.string.cheat_ssh_jump_host_note),
                command(R.string.cheat_ssh_run_one_command_title, "ssh <user>@<host> '<command>'", R.string.cheat_ssh_run_one_command_note)
            )),
            CheatCategory("ssh/tunnels", get(R.string.cheat_ssh_tunnels_category), listOf(
                command(R.string.cheat_ssh_local_forward_title, "ssh -L 8080:localhost:80 <user>@<host>", R.string.cheat_ssh_local_forward_note),
                command(R.string.cheat_ssh_remote_forward_title, "ssh -R 9000:localhost:3000 <user>@<host>", R.string.cheat_ssh_remote_forward_note),
                command(R.string.cheat_ssh_socks_proxy_title, "ssh -D 1080 -N <user>@<host>", R.string.cheat_ssh_socks_proxy_note),
                command(R.string.cheat_ssh_tunnel_only_title, "ssh -fN -L 5432:localhost:5432 <user>@<host>", R.string.cheat_ssh_tunnel_only_note)
            )),
            CheatCategory("ssh/copying_files", get(R.string.cheat_ssh_copying_files_category), listOf(
                command(R.string.cheat_ssh_upload_with_scp_title, "scp <file> <user>@<host>:<path>", R.string.cheat_ssh_upload_with_scp_note),
                command(R.string.cheat_ssh_download_with_scp_title, "scp -r <user>@<host>:<path> .", R.string.cheat_ssh_download_with_scp_note),
                command(R.string.cheat_ssh_sync_with_rsync_title, "rsync -avz --progress <src>/ <user>@<host>:<dest>/", R.string.cheat_ssh_sync_with_rsync_note),
                command(R.string.cheat_ssh_mirror_with_rsync_title, "rsync -avz --delete <src>/ <user>@<host>:<dest>/", R.string.cheat_ssh_mirror_with_rsync_note),
                command(R.string.cheat_ssh_dry_run_title, "rsync -avzn <src>/ <user>@<host>:<dest>/", R.string.cheat_ssh_dry_run_note)
            )),
            CheatCategory("ssh/config_file", get(R.string.cheat_ssh_config_file_category), listOf(
                command(R.string.cheat_ssh_host_entry_title, "Host <alias>\n    HostName <host>\n    User <user>\n    Port 22\n    IdentityFile ~/.ssh/id_ed25519", R.string.cheat_ssh_host_entry_note),
                command(R.string.cheat_ssh_keep_alive_title, "ServerAliveInterval 60", R.string.cheat_ssh_keep_alive_note)
            ))
        )),
        Cheatsheet("tmux", "tmux", listOf(
            CheatCategory("tmux/sessions", get(R.string.cheat_tmux_sessions_category), listOf(
                command(R.string.cheat_tmux_new_session_title, "tmux new -s <name>", R.string.cheat_tmux_new_session_note),
                command(R.string.cheat_tmux_list_sessions_title, "tmux ls", R.string.cheat_tmux_list_sessions_note),
                command(R.string.cheat_tmux_attach_title, "tmux attach -t <name>", R.string.cheat_tmux_attach_note),
                command(R.string.cheat_tmux_detach_title, "Ctrl+b d", R.string.cheat_tmux_detach_note),
                command(R.string.cheat_tmux_kill_session_title, "tmux kill-session -t <name>", R.string.cheat_tmux_kill_session_note)
            )),
            CheatCategory("tmux/windows_panes", get(R.string.cheat_tmux_windows_panes_category), listOf(
                command(R.string.cheat_tmux_new_window_title, "Ctrl+b c", R.string.cheat_tmux_new_window_note),
                command(R.string.cheat_tmux_next_previous_window_title, "Ctrl+b n / Ctrl+b p", R.string.cheat_tmux_next_previous_window_note),
                command(R.string.cheat_tmux_rename_window_title, "Ctrl+b ,", R.string.cheat_tmux_rename_window_note),
                command(R.string.cheat_tmux_split_left_right_title, "Ctrl+b %", R.string.cheat_tmux_split_left_right_note),
                command(R.string.cheat_tmux_split_top_bottom_title, "Ctrl+b \"", R.string.cheat_tmux_split_top_bottom_note),
                command(R.string.cheat_tmux_move_between_panes_title, get(R.string.cheat_tmux_move_between_panes_command), R.string.cheat_tmux_move_between_panes_note),
                command(R.string.cheat_tmux_zoom_pane_title, "Ctrl+b z", R.string.cheat_tmux_zoom_pane_note),
                command(R.string.cheat_tmux_scroll_mode_title, "Ctrl+b [", R.string.cheat_tmux_scroll_mode_note)
            ))
        )),
        Cheatsheet("systemd", "systemd", listOf(
            CheatCategory("systemd/services", get(R.string.cheat_systemd_services_category), listOf(
                command(R.string.cheat_systemd_status_title, "systemctl status <unit>", R.string.cheat_systemd_status_note),
                command(R.string.cheat_systemd_restart_title, "sudo systemctl restart <unit>", R.string.cheat_systemd_restart_note),
                command(R.string.cheat_systemd_enable_at_boot_title, "sudo systemctl enable --now <unit>", R.string.cheat_systemd_enable_at_boot_note),
                command(R.string.cheat_systemd_disable_title, "sudo systemctl disable --now <unit>", R.string.cheat_systemd_disable_note),
                command(R.string.cheat_systemd_running_services_title, "systemctl list-units --type=service --state=running", R.string.cheat_systemd_running_services_note),
                command(R.string.cheat_systemd_failed_units_title, "systemctl --failed", R.string.cheat_systemd_failed_units_note),
                command(R.string.cheat_systemd_reload_unit_files_title, "sudo systemctl daemon-reload", R.string.cheat_systemd_reload_unit_files_note),
                command(R.string.cheat_systemd_show_unit_file_title, "systemctl cat <unit>", R.string.cheat_systemd_show_unit_file_note)
            )),
            CheatCategory("systemd/journalctl", "journalctl", listOf(
                command(R.string.cheat_systemd_follow_a_service_title, "journalctl -u <unit> -f", R.string.cheat_systemd_follow_a_service_note),
                command(R.string.cheat_systemd_since_a_time_title, "journalctl -u <unit> --since \"1 hour ago\"", R.string.cheat_systemd_since_a_time_note),
                command(R.string.cheat_systemd_errors_this_boot_title, "journalctl -b -p err", R.string.cheat_systemd_errors_this_boot_note),
                command(R.string.cheat_systemd_kernel_messages_title, "journalctl -k", R.string.cheat_systemd_kernel_messages_note),
                command(R.string.cheat_systemd_disk_usage_title, "journalctl --disk-usage", R.string.cheat_systemd_disk_usage_note),
                command(R.string.cheat_systemd_trim_the_journal_title, "sudo journalctl --vacuum-time=7d", R.string.cheat_systemd_trim_the_journal_note)
            ))
        )),
        Cheatsheet("curl", "curl", listOf(
            CheatCategory("curl/requests", get(R.string.cheat_curl_requests_category), listOf(
                command(R.string.cheat_curl_show_headers_too_title, "curl -i <url>", R.string.cheat_curl_show_headers_too_note),
                command(R.string.cheat_curl_headers_only_title, "curl -I <url>", R.string.cheat_curl_headers_only_note),
                command(R.string.cheat_curl_follow_redirects_title, "curl -L <url>", R.string.cheat_curl_follow_redirects_note),
                command(R.string.cheat_curl_post_json_title, "curl -X POST -H \"Content-Type: application/json\" -d '{\"key\":\"value\"}' <url>", R.string.cheat_curl_post_json_note),
                command(R.string.cheat_curl_bearer_token_title, "curl -H \"Authorization: Bearer <token>\" <url>", R.string.cheat_curl_bearer_token_note),
                command(R.string.cheat_curl_basic_auth_title, "curl -u <user>:<password> <url>", R.string.cheat_curl_basic_auth_note),
                command(R.string.cheat_curl_upload_a_file_title, "curl -F \"file=@<path>\" <url>", R.string.cheat_curl_upload_a_file_note)
            )),
            CheatCategory("curl/files_debugging", get(R.string.cheat_curl_files_debugging_category), listOf(
                command(R.string.cheat_curl_save_to_file_title, "curl -o <file> <url>", R.string.cheat_curl_save_to_file_note),
                command(R.string.cheat_curl_keep_remote_name_title, "curl -O <url>", R.string.cheat_curl_keep_remote_name_note),
                command(R.string.cheat_curl_resume_download_title, "curl -C - -O <url>", R.string.cheat_curl_resume_download_note),
                command(R.string.cheat_curl_verbose_title, "curl -v <url>", R.string.cheat_curl_verbose_note),
                command(R.string.cheat_curl_skip_tls_check_title, "curl -k <url>", R.string.cheat_curl_skip_tls_check_note),
                command(R.string.cheat_curl_pin_host_to_ip_title, "curl --resolve <host>:443:<ip> https://<host>/", R.string.cheat_curl_pin_host_to_ip_note),
                command(R.string.cheat_curl_status_and_timing_title, "curl -s -o /dev/null -w \"%{http_code} %{time_total}s\\n\" <url>", R.string.cheat_curl_status_and_timing_note)
            ))
        )),
        Cheatsheet("jq", "jq", listOf(
            CheatCategory("jq/reading", get(R.string.cheat_jq_reading_category), listOf(
                command(R.string.cheat_jq_pretty_print_title, "jq . <file>", R.string.cheat_jq_pretty_print_note),
                command(R.string.cheat_jq_compact_title, "jq -c . <file>", R.string.cheat_jq_compact_note),
                command(R.string.cheat_jq_field_title, "jq '.key' <file>", R.string.cheat_jq_field_note),
                command(R.string.cheat_jq_array_item_title, "jq '.items[0]' <file>", R.string.cheat_jq_array_item_note),
                command(R.string.cheat_jq_raw_string_title, "jq -r '.name' <file>", R.string.cheat_jq_raw_string_note),
                command(R.string.cheat_jq_keys_and_length_title, "jq 'keys, length' <file>", R.string.cheat_jq_keys_and_length_note)
            )),
            CheatCategory("jq/filtering_shaping", get(R.string.cheat_jq_filtering_shaping_category), listOf(
                command(R.string.cheat_jq_filter_items_title, "jq '.[] | select(.age > 30)' <file>", R.string.cheat_jq_filter_items_note),
                command(R.string.cheat_jq_map_a_field_title, "jq 'map(.name)' <file>", R.string.cheat_jq_map_a_field_note),
                command(R.string.cheat_jq_pick_fields_title, "jq '[.[] | {id, name}]' <file>", R.string.cheat_jq_pick_fields_note),
                command(R.string.cheat_jq_group_title, "jq 'group_by(.type)' <file>", R.string.cheat_jq_group_note),
                command(R.string.cheat_jq_pass_a_variable_title, "jq --arg v \"<value>\" '.[] | select(.id == \$v)' <file>", R.string.cheat_jq_pass_a_variable_note),
                command(R.string.cheat_jq_merge_files_title, "jq -s '.' <file1> <file2>", R.string.cheat_jq_merge_files_note),
                command(R.string.cheat_jq_to_csv_title, "jq -r '.[] | [.id, .name] | @csv' <file>", R.string.cheat_jq_to_csv_note)
            ))
        )),
        Cheatsheet("openssl", "OpenSSL", listOf(
            CheatCategory("openssl/certificates", get(R.string.cheat_openssl_certificates_category), listOf(
                command(R.string.cheat_openssl_inspect_certificate_title, "openssl x509 -in <cert.pem> -noout -text", R.string.cheat_openssl_inspect_certificate_note),
                command(R.string.cheat_openssl_validity_dates_title, "openssl x509 -in <cert.pem> -noout -dates", R.string.cheat_openssl_validity_dates_note),
                command(R.string.cheat_openssl_fingerprint_title, "openssl x509 -in <cert.pem> -noout -fingerprint -sha256", R.string.cheat_openssl_fingerprint_note),
                command(R.string.cheat_openssl_server_certificate_title, "openssl s_client -connect <host>:443 -servername <host>", R.string.cheat_openssl_server_certificate_note),
                command(R.string.cheat_openssl_der_to_pem_title, "openssl x509 -inform der -in <cert.der> -out <cert.pem>", R.string.cheat_openssl_der_to_pem_note)
            )),
            CheatCategory("openssl/keys_requests", get(R.string.cheat_openssl_keys_requests_category), listOf(
                command(R.string.cheat_openssl_rsa_key_title, "openssl genrsa -out <key.pem> 4096", R.string.cheat_openssl_rsa_key_note),
                command(R.string.cheat_openssl_ed25519_key_title, "openssl genpkey -algorithm ed25519 -out <key.pem>", R.string.cheat_openssl_ed25519_key_note),
                command(R.string.cheat_openssl_public_key_title, "openssl pkey -in <key.pem> -pubout", R.string.cheat_openssl_public_key_note),
                command(R.string.cheat_openssl_signing_request_title, "openssl req -new -key <key.pem> -out <csr.pem>", R.string.cheat_openssl_signing_request_note),
                command(R.string.cheat_openssl_inspect_request_title, "openssl req -in <csr.pem> -noout -text", R.string.cheat_openssl_inspect_request_note),
                command(R.string.cheat_openssl_self_signed_cert_title, "openssl req -x509 -newkey rsa:4096 -nodes -keyout key.pem -out cert.pem -days 365 -subj \"/CN=localhost\"", R.string.cheat_openssl_self_signed_cert_note),
                command(R.string.cheat_openssl_pkcs_12_bundle_title, "openssl pkcs12 -export -inkey <key.pem> -in <cert.pem> -out <bundle.p12>", R.string.cheat_openssl_pkcs_12_bundle_note)
            )),
            CheatCategory("openssl/utilities", get(R.string.cheat_openssl_utilities_category), listOf(
                command(R.string.cheat_openssl_random_bytes_title, "openssl rand -hex 32", R.string.cheat_openssl_random_bytes_note),
                command(R.string.cheat_openssl_file_hash_title, "openssl dgst -sha256 <file>", R.string.cheat_openssl_file_hash_note),
                command(R.string.cheat_openssl_base64_encode_title, "openssl base64 -in <file>", R.string.cheat_openssl_base64_encode_note)
            ))
        )),
        Cheatsheet("docker", "Docker", listOf(
            CheatCategory("docker/containers", get(R.string.cheat_docker_containers_category), listOf(
                command(R.string.cheat_docker_run_detached_title, "docker run -d -p 80:80 <image>", R.string.cheat_docker_run_detached_note),
                command(R.string.cheat_docker_list_running_title, "docker ps", R.string.cheat_docker_list_running_note),
                command(R.string.cheat_docker_list_all_title, "docker ps -a", R.string.cheat_docker_list_all_note),
                command(R.string.cheat_docker_stop_container_title, "docker stop <id>", R.string.cheat_docker_stop_container_note),
                command(R.string.cheat_docker_remove_container_title, "docker rm -f <id>", R.string.cheat_docker_remove_container_note),
                command(R.string.cheat_docker_view_logs_title, "docker logs -f <id>", R.string.cheat_docker_view_logs_note),
                command(R.string.cheat_docker_execute_shell_title, "docker exec -it <id> /bin/sh", R.string.cheat_docker_execute_shell_note)
            )),
            CheatCategory("docker/images", get(R.string.cheat_docker_images_category), listOf(
                command(R.string.cheat_docker_list_images_title, "docker images", R.string.cheat_docker_list_images_note),
                command(R.string.cheat_docker_remove_image_title, "docker rmi <id>", R.string.cheat_docker_remove_image_note),
                command(R.string.cheat_docker_build_image_title, "docker build -t <name>:<tag> .", R.string.cheat_docker_build_image_note),
                command(R.string.cheat_docker_pull_image_title, "docker pull <image>", R.string.cheat_docker_pull_image_note),
                command(R.string.cheat_docker_prune_system_title, "docker system prune -a", R.string.cheat_docker_prune_system_note)
            )),
            CheatCategory("docker/docker_compose", "Docker Compose", listOf(
                command(R.string.cheat_docker_start_services_title, "docker compose up -d", R.string.cheat_docker_start_services_note),
                command(R.string.cheat_docker_stop_services_title, "docker compose down", R.string.cheat_docker_stop_services_note),
                command(R.string.cheat_docker_view_compose_logs_title, "docker compose logs -f", R.string.cheat_docker_view_compose_logs_note)
            ))
        )),
        Cheatsheet("kubernetes", "Kubernetes", listOf(
            CheatCategory("kubernetes/pods", get(R.string.cheat_kubernetes_pods_category), listOf(
                command(R.string.cheat_kubernetes_list_pods_title, "kubectl get pods -A", R.string.cheat_kubernetes_list_pods_note),
                command(R.string.cheat_kubernetes_describe_pod_title, "kubectl describe pod <name>", R.string.cheat_kubernetes_describe_pod_note),
                command(R.string.cheat_kubernetes_delete_pod_title, "kubectl delete pod <name>", R.string.cheat_kubernetes_delete_pod_note),
                command(R.string.cheat_kubernetes_pod_logs_title, "kubectl logs <name> -f", R.string.cheat_kubernetes_pod_logs_note),
                command(R.string.cheat_kubernetes_execute_in_pod_title, "kubectl exec -it <name> -- /bin/sh", R.string.cheat_kubernetes_execute_in_pod_note)
            )),
            CheatCategory("kubernetes/deployments_services", get(R.string.cheat_kubernetes_deployments_services_category), listOf(
                command(R.string.cheat_kubernetes_list_deployments_title, "kubectl get deployments", R.string.cheat_kubernetes_list_deployments_note),
                command(R.string.cheat_kubernetes_scale_deployment_title, "kubectl scale deployment <name> --replicas=3", R.string.cheat_kubernetes_scale_deployment_note),
                command(R.string.cheat_kubernetes_rollout_status_title, "kubectl rollout status deployment/<name>", R.string.cheat_kubernetes_rollout_status_note),
                command(R.string.cheat_kubernetes_list_services_title, "kubectl get svc", R.string.cheat_kubernetes_list_services_note),
                command(R.string.cheat_kubernetes_port_forward_title, "kubectl port-forward svc/<name> 8080:80", R.string.cheat_kubernetes_port_forward_note)
            )),
            CheatCategory("kubernetes/cluster", get(R.string.cheat_kubernetes_cluster_category), listOf(
                command(R.string.cheat_kubernetes_cluster_info_title, "kubectl cluster-info", R.string.cheat_kubernetes_cluster_info_note),
                command(R.string.cheat_kubernetes_list_nodes_title, "kubectl get nodes", R.string.cheat_kubernetes_list_nodes_note),
                command(R.string.cheat_kubernetes_change_context_title, "kubectl config use-context <name>", R.string.cheat_kubernetes_change_context_note)
            ))
        )),
        Cheatsheet("helm", "Helm", listOf(
            CheatCategory("helm/repositories", get(R.string.cheat_helm_repositories_category), listOf(
                command(R.string.cheat_helm_add_repo_title, "helm repo add <name> <url>", R.string.cheat_helm_add_repo_note),
                command(R.string.cheat_helm_update_repos_title, "helm repo update", R.string.cheat_helm_update_repos_note),
                command(R.string.cheat_helm_search_charts_title, "helm search repo <keyword>", R.string.cheat_helm_search_charts_note),
                command(R.string.cheat_helm_default_values_title, "helm show values <chart>", R.string.cheat_helm_default_values_note)
            )),
            CheatCategory("helm/releases", get(R.string.cheat_helm_releases_category), listOf(
                command(R.string.cheat_helm_install_title, "helm install <release> <chart> -n <namespace> --create-namespace", R.string.cheat_helm_install_note),
                command(R.string.cheat_helm_install_or_upgrade_title, "helm upgrade --install <release> <chart> -f values.yaml", R.string.cheat_helm_install_or_upgrade_note),
                command(R.string.cheat_helm_list_releases_title, "helm list -A", R.string.cheat_helm_list_releases_note),
                command(R.string.cheat_helm_release_history_title, "helm history <release>", R.string.cheat_helm_release_history_note),
                command(R.string.cheat_helm_roll_back_title, "helm rollback <release> <revision>", R.string.cheat_helm_roll_back_note),
                command(R.string.cheat_helm_uninstall_title, "helm uninstall <release>", R.string.cheat_helm_uninstall_note),
                command(R.string.cheat_helm_render_locally_title, "helm template <release> <chart>", R.string.cheat_helm_render_locally_note)
            ))
        )),
        Cheatsheet("gradle", "Gradle / Android", listOf(
            CheatCategory("gradle/builds", get(R.string.cheat_gradle_builds_category), listOf(
                command(R.string.cheat_gradle_list_tasks_title, "./gradlew tasks", R.string.cheat_gradle_list_tasks_note),
                command(R.string.cheat_gradle_debug_apk_title, "./gradlew assembleDebug", R.string.cheat_gradle_debug_apk_note),
                command(R.string.cheat_gradle_release_apk_title, "./gradlew assembleRelease", R.string.cheat_gradle_release_apk_note),
                command(R.string.cheat_gradle_release_bundle_title, "./gradlew bundleRelease", R.string.cheat_gradle_release_bundle_note),
                command(R.string.cheat_gradle_install_on_device_title, "./gradlew installDebug", R.string.cheat_gradle_install_on_device_note),
                command(R.string.cheat_gradle_unit_tests_title, "./gradlew testDebugUnitTest", R.string.cheat_gradle_unit_tests_note),
                command(R.string.cheat_gradle_device_tests_title, "./gradlew connectedAndroidTest", R.string.cheat_gradle_device_tests_note),
                command(R.string.cheat_gradle_lint_title, "./gradlew lintDebug", R.string.cheat_gradle_lint_note),
                command(R.string.cheat_gradle_clean_title, "./gradlew clean", R.string.cheat_gradle_clean_note)
            )),
            CheatCategory("gradle/diagnostics", get(R.string.cheat_gradle_diagnostics_category), listOf(
                command(R.string.cheat_gradle_signing_report_title, "./gradlew signingReport", R.string.cheat_gradle_signing_report_note),
                command(R.string.cheat_gradle_dependency_tree_title, "./gradlew :app:dependencies --configuration releaseRuntimeClasspath", R.string.cheat_gradle_dependency_tree_note),
                command(R.string.cheat_gradle_why_this_version_title, "./gradlew :app:dependencyInsight --dependency <name> --configuration releaseRuntimeClasspath", R.string.cheat_gradle_why_this_version_note),
                command(R.string.cheat_gradle_stack_trace_title, "./gradlew <task> --stacktrace", R.string.cheat_gradle_stack_trace_note),
                command(R.string.cheat_gradle_stop_daemons_title, "./gradlew --stop", R.string.cheat_gradle_stop_daemons_note),
                command(R.string.cheat_gradle_update_wrapper_title, "./gradlew wrapper --gradle-version <version>", R.string.cheat_gradle_update_wrapper_note)
            )),
            CheatCategory("gradle/signing", get(R.string.cheat_gradle_signing_category), listOf(
                command(R.string.cheat_gradle_new_keystore_title, "keytool -genkeypair -v -keystore <file>.jks -alias <alias> -keyalg RSA -keysize 4096 -validity 10000", R.string.cheat_gradle_new_keystore_note),
                command(R.string.cheat_gradle_inspect_keystore_title, "keytool -list -v -keystore <file>.jks", R.string.cheat_gradle_inspect_keystore_note),
                command(R.string.cheat_gradle_verify_apk_title, "apksigner verify --print-certs <app.apk>", R.string.cheat_gradle_verify_apk_note)
            ))
        )),
        Cheatsheet("regex", get(R.string.cheat_regex_sheet), listOf(
            CheatCategory("regex/character_classes", get(R.string.cheat_regex_character_classes_category), listOf(
                command(R.string.cheat_regex_any_character_title, ".", R.string.cheat_regex_any_character_note),
                command(R.string.cheat_regex_digit_title, "\\d", R.string.cheat_regex_digit_note),
                command(R.string.cheat_regex_word_character_title, "\\w", R.string.cheat_regex_word_character_note),
                command(R.string.cheat_regex_whitespace_title, "\\s", R.string.cheat_regex_whitespace_note),
                command(R.string.cheat_regex_negated_classes_title, "\\D, \\W, \\S", R.string.cheat_regex_negated_classes_note)
            )),
            CheatCategory("regex/quantifiers", get(R.string.cheat_regex_quantifiers_category), listOf(
                command(R.string.cheat_regex_zero_or_more_title, "*", R.string.cheat_regex_zero_or_more_note),
                command(R.string.cheat_regex_one_or_more_title, "+", R.string.cheat_regex_one_or_more_note),
                command(R.string.cheat_regex_optional_title, "?", R.string.cheat_regex_optional_note),
                command(R.string.cheat_regex_exact_count_title, "{N}", R.string.cheat_regex_exact_count_note),
                command(R.string.cheat_regex_range_count_title, "{N,M}", R.string.cheat_regex_range_count_note)
            )),
            CheatCategory("regex/anchors_boundaries", get(R.string.cheat_regex_anchors_boundaries_category), listOf(
                command(R.string.cheat_regex_start_of_string_title, "^", R.string.cheat_regex_start_of_string_note),
                command(R.string.cheat_regex_end_of_string_title, "$", R.string.cheat_regex_end_of_string_note),
                command(R.string.cheat_regex_word_boundary_title, "\\b", R.string.cheat_regex_word_boundary_note)
            )),
            CheatCategory("regex/groups", get(R.string.cheat_regex_groups_category), listOf(
                command(R.string.cheat_regex_capture_group_title, "(abc)", R.string.cheat_regex_capture_group_note),
                command(R.string.cheat_regex_non_capturing_group_title, "(?:abc)", R.string.cheat_regex_non_capturing_group_note),
                command(R.string.cheat_regex_alternation_title, "a|b", R.string.cheat_regex_alternation_note)
            ))
        )),
        Cheatsheet("vim", "Vim", listOf(
            CheatCategory("vim/modes_exiting", get(R.string.cheat_vim_modes_exiting_category), listOf(
                command(R.string.cheat_vim_insert_mode_title, "i", R.string.cheat_vim_insert_mode_note),
                command(R.string.cheat_vim_normal_mode_title, "Esc", R.string.cheat_vim_normal_mode_note),
                command(R.string.cheat_vim_save_write_title, ":w", R.string.cheat_vim_save_write_note),
                command(R.string.cheat_vim_quit_title, ":q", R.string.cheat_vim_quit_note),
                command(R.string.cheat_vim_save_quit_title, ":wq", R.string.cheat_vim_save_quit_note),
                command(R.string.cheat_vim_force_quit_title, ":q!", R.string.cheat_vim_force_quit_note)
            )),
            CheatCategory("vim/navigation", get(R.string.cheat_vim_navigation_category), listOf(
                command(R.string.cheat_vim_basic_movement_title, "h j k l", R.string.cheat_vim_basic_movement_note),
                command(R.string.cheat_vim_word_forward_title, "w", R.string.cheat_vim_word_forward_note),
                command(R.string.cheat_vim_word_backward_title, "b", R.string.cheat_vim_word_backward_note),
                command(R.string.cheat_vim_start_end_of_line_title, "0 / $", R.string.cheat_vim_start_end_of_line_note),
                command(R.string.cheat_vim_file_top_bottom_title, "gg / G", R.string.cheat_vim_file_top_bottom_note)
            )),
            CheatCategory("vim/editing", get(R.string.cheat_vim_editing_category), listOf(
                command(R.string.cheat_vim_delete_line_title, "dd", R.string.cheat_vim_delete_line_note),
                command(R.string.cheat_vim_delete_word_title, "dw", R.string.cheat_vim_delete_word_note),
                command(R.string.cheat_vim_undo_redo_title, "u / Ctrl+r", R.string.cheat_vim_undo_redo_note),
                command(R.string.cheat_vim_copy_line_title, "yy", R.string.cheat_vim_copy_line_note),
                command(R.string.cheat_vim_paste_title, "p", R.string.cheat_vim_paste_note)
            )),
            CheatCategory("vim/search_replace", get(R.string.cheat_vim_search_replace_category), listOf(
                command(R.string.cheat_vim_search_forward_title, "/pattern", R.string.cheat_vim_search_forward_note),
                command(R.string.cheat_vim_search_backward_title, "?pattern", R.string.cheat_vim_search_backward_note),
                command(R.string.cheat_vim_next_prev_match_title, "n / N", R.string.cheat_vim_next_prev_match_note),
                command(R.string.cheat_vim_global_replace_title, ":%s/old/new/g", R.string.cheat_vim_global_replace_note)
            ))
        )),
        Cheatsheet("sql", "SQL", listOf(
            CheatCategory("sql/querying_data", get(R.string.cheat_sql_querying_data_category), listOf(
                command(R.string.cheat_sql_select_all_title, "SELECT * FROM table;", R.string.cheat_sql_select_all_note),
                command(R.string.cheat_sql_select_distinct_title, "SELECT DISTINCT col FROM table;", R.string.cheat_sql_select_distinct_note),
                command(R.string.cheat_sql_filter_results_title, "SELECT * FROM table WHERE col = 'val';", R.string.cheat_sql_filter_results_note),
                command(R.string.cheat_sql_sort_results_title, "SELECT * FROM table ORDER BY col DESC;", R.string.cheat_sql_sort_results_note)
            )),
            CheatCategory("sql/data_modification", get(R.string.cheat_sql_data_modification_category), listOf(
                command(R.string.cheat_sql_insert_row_title, "INSERT INTO table (col1, col2) VALUES (v1, v2);", R.string.cheat_sql_insert_row_note),
                command(R.string.cheat_sql_update_row_title, "UPDATE table SET col = new_val WHERE condition;", R.string.cheat_sql_update_row_note),
                command(R.string.cheat_sql_delete_row_title, "DELETE FROM table WHERE condition;", R.string.cheat_sql_delete_row_note)
            )),
            CheatCategory("sql/joins_aggregation", get(R.string.cheat_sql_joins_aggregation_category), listOf(
                command(R.string.cheat_sql_inner_join_title, "SELECT * FROM t1 INNER JOIN t2 ON t1.id = t2.id;", R.string.cheat_sql_inner_join_note),
                command(R.string.cheat_sql_left_join_title, "SELECT * FROM t1 LEFT JOIN t2 ON t1.id = t2.id;", R.string.cheat_sql_left_join_note),
                command(R.string.cheat_sql_count_rows_title, "SELECT COUNT(*) FROM table;", R.string.cheat_sql_count_rows_note),
                command(R.string.cheat_sql_group_by_title, "SELECT col, COUNT(*) FROM table GROUP BY col;", R.string.cheat_sql_group_by_note)
            ))
        )),
        Cheatsheet("adb", "ADB", listOf(
            CheatCategory("adb/devices_connection", get(R.string.cheat_adb_devices_connection_category), listOf(
                command(R.string.cheat_adb_list_devices_title, "adb devices", R.string.cheat_adb_list_devices_note),
                command(R.string.cheat_adb_connect_wi_fi_title, "adb connect <ip>:<port>", R.string.cheat_adb_connect_wi_fi_note),
                command(R.string.cheat_adb_restart_server_title, "adb kill-server && adb start-server", R.string.cheat_adb_restart_server_note)
            )),
            CheatCategory("adb/app_management", get(R.string.cheat_adb_app_management_category), listOf(
                command(R.string.cheat_adb_install_apk_title, "adb install app.apk", R.string.cheat_adb_install_apk_note),
                command(R.string.cheat_adb_uninstall_app_title, "adb uninstall com.package.name", R.string.cheat_adb_uninstall_app_note),
                command(R.string.cheat_adb_clear_app_data_title, "adb shell pm clear com.package.name", R.string.cheat_adb_clear_app_data_note)
            )),
            CheatCategory("adb/files_shell", get(R.string.cheat_adb_files_shell_category), listOf(
                command(R.string.cheat_adb_push_file_title, "adb push local.txt /sdcard/", R.string.cheat_adb_push_file_note),
                command(R.string.cheat_adb_pull_file_title, "adb pull /sdcard/file.txt .", R.string.cheat_adb_pull_file_note),
                command(R.string.cheat_adb_open_shell_title, "adb shell", R.string.cheat_adb_open_shell_note),
                command(R.string.cheat_adb_view_logs_title, "adb logcat", R.string.cheat_adb_view_logs_note)
            ))
        )),
        Cheatsheet("packages", "npm / pip", listOf(
            CheatCategory("packages/npm", "npm", listOf(
                command(R.string.cheat_packages_npm_install_title, "npm install", R.string.cheat_packages_npm_install_note),
                command(R.string.cheat_packages_clean_install_title, "npm ci", R.string.cheat_packages_clean_install_note),
                command(R.string.cheat_packages_npm_add_package_title, "npm install <pkg>", R.string.cheat_packages_npm_add_package_note),
                command(R.string.cheat_packages_add_dev_package_title, "npm install -D <pkg>", R.string.cheat_packages_add_dev_package_note),
                command(R.string.cheat_packages_npm_run_script_title, "npm run <script>", R.string.cheat_packages_npm_run_script_note),
                command(R.string.cheat_packages_npm_outdated_title, "npm outdated", R.string.cheat_packages_npm_outdated_note),
                command(R.string.cheat_packages_why_installed_title, "npm ls <pkg>", R.string.cheat_packages_why_installed_note),
                command(R.string.cheat_packages_npm_run_without_install_title, "npx <command>", R.string.cheat_packages_npm_run_without_install_note),
                command(R.string.cheat_packages_fix_advisories_title, "npm audit fix", R.string.cheat_packages_fix_advisories_note)
            )),
            CheatCategory("packages/pnpm", "pnpm", listOf(
                command(R.string.cheat_packages_pnpm_install_title, "pnpm install", R.string.cheat_packages_pnpm_install_note),
                command(R.string.cheat_packages_pnpm_add_package_title, "pnpm add <pkg>", R.string.cheat_packages_pnpm_add_package_note),
                command(R.string.cheat_packages_pnpm_run_script_title, "pnpm <script>", R.string.cheat_packages_pnpm_run_script_note),
                command(R.string.cheat_packages_pnpm_run_without_install_title, "pnpm dlx <command>", R.string.cheat_packages_pnpm_run_without_install_note)
            )),
            CheatCategory("packages/pip", "pip", listOf(
                command(R.string.cheat_packages_create_venv_title, "python -m venv .venv", R.string.cheat_packages_create_venv_note),
                command(R.string.cheat_packages_activate_venv_title, "source .venv/bin/activate", R.string.cheat_packages_activate_venv_note),
                command(R.string.cheat_packages_install_package_title, "pip install <pkg>", R.string.cheat_packages_install_package_note),
                command(R.string.cheat_packages_install_from_file_title, "pip install -r requirements.txt", R.string.cheat_packages_install_from_file_note),
                command(R.string.cheat_packages_freeze_title, "pip freeze > requirements.txt", R.string.cheat_packages_freeze_note),
                command(R.string.cheat_packages_pip_outdated_title, "pip list --outdated", R.string.cheat_packages_pip_outdated_note),
                command(R.string.cheat_packages_package_info_title, "pip show <pkg>", R.string.cheat_packages_package_info_note)
            ))
        )),
        Cheatsheet("powershell", "PowerShell", listOf(
            CheatCategory("powershell/files", get(R.string.cheat_powershell_files_category), listOf(
                command(R.string.cheat_powershell_list_files_title, "Get-ChildItem -Force", R.string.cheat_powershell_list_files_note),
                command(R.string.cheat_powershell_find_files_title, "Get-ChildItem -Recurse -Filter *.log", R.string.cheat_powershell_find_files_note),
                command(R.string.cheat_powershell_tail_a_file_title, "Get-Content <file> -Tail 50 -Wait", R.string.cheat_powershell_tail_a_file_note),
                command(R.string.cheat_powershell_search_text_title, "Select-String -Path *.txt -Pattern \"<text>\"", R.string.cheat_powershell_search_text_note),
                command(R.string.cheat_powershell_copy_folder_title, "Copy-Item <src> <dest> -Recurse", R.string.cheat_powershell_copy_folder_note),
                command(R.string.cheat_powershell_delete_folder_title, "Remove-Item <path> -Recurse -Force", R.string.cheat_powershell_delete_folder_note),
                command(R.string.cheat_powershell_new_folder_title, "New-Item -ItemType Directory <dir>", R.string.cheat_powershell_new_folder_note)
            )),
            CheatCategory("powershell/system", get(R.string.cheat_powershell_system_category), listOf(
                command(R.string.cheat_powershell_top_processes_title, "Get-Process | Sort-Object CPU -Descending | Select-Object -First 10", R.string.cheat_powershell_top_processes_note),
                command(R.string.cheat_powershell_stop_process_title, "Stop-Process -Name <name>", R.string.cheat_powershell_stop_process_note),
                command(R.string.cheat_powershell_running_services_title, "Get-Service | Where-Object Status -eq Running", R.string.cheat_powershell_running_services_note),
                command(R.string.cheat_powershell_listening_ports_title, "Get-NetTCPConnection -State Listen", R.string.cheat_powershell_listening_ports_note),
                command(R.string.cheat_powershell_test_a_port_title, "Test-NetConnection <host> -Port <port>", R.string.cheat_powershell_test_a_port_note),
                command(R.string.cheat_powershell_show_path_title, "\$env:PATH -split ';'", R.string.cheat_powershell_show_path_note),
                command(R.string.cheat_powershell_where_is_a_command_title, "Get-Command <name>", R.string.cheat_powershell_where_is_a_command_note),
                command(R.string.cheat_powershell_examples_title, "Get-Help <cmdlet> -Examples", R.string.cheat_powershell_examples_note)
            ))
        )),
    )
}
