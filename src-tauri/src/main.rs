// Hides the extra console window on Windows release builds.
#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

mod commands;
mod discord;
mod state;
mod updater;

fn main() {
    tauri::Builder::default()
        .plugin(tauri_plugin_dialog::init())
        .plugin(tauri_plugin_opener::init())
        .plugin(tauri_plugin_updater::Builder::new().build())
        .manage(state::AppState::new())
        .setup(|app| {
            use tauri::Manager;
            // Bundled Aurora Client jars ship as app resources.
            if let Ok(dir) = app.path().resource_dir() {
                let st = app.state::<state::AppState>();
                st.client_jars.lock().unwrap().insert(0, dir.join("resources").join("client"));
            }
            let launcher = app.state::<state::AppState>().settings().launcher;
            discord::configure(&launcher.discord_app_id, launcher.discord_presence);
            discord::in_launcher();
            Ok(())
        })
        .invoke_handler(tauri::generate_handler![
            commands::get_settings,
            commands::save_settings,
            commands::skins_list,
            commands::skins_add,
            commands::skins_add_file,
            commands::skins_update,
            commands::skins_remove,
            commands::skins_profile,
            commands::skins_apply,
            commands::skins_set_cape,
            commands::set_background,
            commands::clear_background,
            commands::background_data_url,
            commands::system_info,
            commands::detect_java,
            commands::open_url,
            commands::open_folder,
            commands::list_versions,
            commands::fabric_loaders,
            commands::client_info,
            commands::list_instances,
            commands::get_instance,
            commands::create_instance,
            commands::update_instance,
            commands::delete_instance,
            commands::duplicate_instance,
            commands::set_instance_icon,
            commands::set_instance_art,
            commands::list_content,
            commands::set_content_enabled,
            commands::delete_content,
            commands::add_local_content,
            commands::mrpack_summary,
            commands::import_mrpack,
            commands::modrinth_search,
            commands::modrinth_versions,
            commands::modrinth_install,
            commands::modrinth_install_modpack,
            commands::installed_projects,
            commands::content_meta,
            commands::check_content_updates,
            commands::apply_content_updates,
            commands::curseforge_available,
            commands::list_accounts,
            commands::ms_login_start,
            commands::ms_login_cancel,
            commands::add_offline_account,
            commands::remove_account,
            commands::set_active_account,
            commands::get_log,
            commands::kill_instance,
            commands::repair_instance,
            commands::list_servers,
            commands::ping_server,
            commands::add_favorite_server,
            commands::remove_favorite_server,
            commands::list_backups,
            commands::create_backup,
            commands::restore_backup,
            commands::delete_backup,
            commands::launch_instance,
            updater::check_launcher_update,
            updater::install_launcher_update,
        ])
        .run(tauri::generate_context!())
        .expect("error while running Aurora Launcher");
}
