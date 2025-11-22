package com.mbg;

import com.mbg.dao.*;
import com.mbg.model.*;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import java.util.Scanner;

public class MainApp {

    private static UserDao userDao = new UserDao();
    private static BahanBakuDao bahanDao = new BahanBakuDao();
    private static PermintaanDao permintaanDao = new PermintaanDao();
    private static PermintaanDetailDao detailDao = new PermintaanDetailDao();
    private static Scanner scanner = new Scanner(System.in);
    private static User currentUser;

    public static void main(String[] args) {
        try {
            System.out.println("=== SISTEM MBG (JAVA JDBC TEMPLATE) ===");
            
            // 1. Simulasi Login
            System.out.print("Masukkan Email: ");
            String email = scanner.nextLine();
            // Untuk demo, password diabaikan validasinya karena hash laravel kompleks
            // Namun logikanya user diambil berdasarkan email
            currentUser = userDao.login(email, ""); 

            if (currentUser == null) {
                System.out.println("User tidak ditemukan.");
                return;
            }

            System.out.println("Login Berhasil! Halo, " + currentUser.getName() + " (" + currentUser.getRole() + ")");

            if (currentUser.getRole().equals("gudang")) {
                menuGudang();
            } else if (currentUser.getRole().equals("dapur")) {
                menuDapur();
            }

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    // --- MENU DAPUR ---
    private static void menuDapur() throws Exception {
        while (true) {
            System.out.println("\n--- Menu Dapur ---");
            System.out.println("1. Lihat Stok Bahan");
            System.out.println("2. Buat Permintaan");
            System.out.println("3. Keluar");
            System.out.print("Pilih: ");
            int choice = Integer.parseInt(scanner.nextLine());

            if (choice == 1) {
                List<BahanBaku> bahans = bahanDao.getAll();
                System.out.printf("%-5s %-20s %-10s %-10s %-15s\n", "ID", "Nama", "Jumlah", "Satuan", "Status");
                for (BahanBaku b : bahans) {
                    System.out.printf("%-5d %-20s %-10d %-10s %-15s\n", 
                        b.getId(), b.getNama(), b.getJumlah(), b.getSatuan(), b.getStatus());
                }
            } else if (choice == 2) {
                buatPermintaan();
            } else {
                break;
            }
        }
    }

    private static void buatPermintaan() throws Exception {
        Permintaan p = new Permintaan();
        p.setPemohonId(currentUser.getId());
        p.setTglMasak(Date.valueOf(LocalDate.now().plusDays(1))); // Masak besok
        
        System.out.print("Menu Masakan: ");
        p.setMenuMakan(scanner.nextLine());
        
        System.out.print("Jumlah Porsi: ");
        p.setJumlahPorsi(Integer.parseInt(scanner.nextLine()));
        
        p.setStatus("menunggu");
        p.setCreatedAt(new Timestamp(System.currentTimeMillis()));

        // Simpan Header Permintaan
        p = permintaanDao.save(p);
        System.out.println("Header permintaan dibuat ID: " + p.getId());

        // Tambah Detail Bahan
        while (true) {
            System.out.print("Masukkan ID Bahan Baku (0 untuk selesai): ");
            int bahanId = Integer.parseInt(scanner.nextLine());
            if (bahanId == 0) break;

            System.out.print("Jumlah Diminta: ");
            int qty = Integer.parseInt(scanner.nextLine());

            PermintaanDetail det = new PermintaanDetail();
            det.setPermintaanId(p.getId());
            det.setBahanId(bahanId);
            det.setJumlahDiminta(qty);
            detailDao.save(det);
        }
        System.out.println("Permintaan berhasil dikirim ke Gudang!");
    }

    // --- MENU GUDANG ---
    private static void menuGudang() throws Exception {
        while (true) {
            System.out.println("\n--- Menu Gudang ---");
            System.out.println("1. Kelola Permintaan (Approve/Reject)");
            System.out.println("2. Lihat Semua Bahan Baku");
            System.out.println("3. Keluar");
            System.out.print("Pilih: ");
            int choice = Integer.parseInt(scanner.nextLine());

            if (choice == 1) {
                kelolaPermintaan();
            } else if (choice == 2) {
                List<BahanBaku> bahans = bahanDao.getAll();
                for (BahanBaku b : bahans) {
                    System.out.println(b.getNama() + " | Stok: " + b.getJumlah() + " | Exp: " + b.getTanggalKadaluarsa());
                }
            } else {
                break;
            }
        }
    }

    private static void kelolaPermintaan() throws Exception {
        List<Permintaan> pendings = permintaanDao.getPendingRequests();
        if (pendings.isEmpty()) {
            System.out.println("Tidak ada permintaan baru.");
            return;
        }

        for (Permintaan p : pendings) {
            // Manual Eager Loading karena Template DAO basic tidak support join otomatis
            User pemohon = userDao.get(p.getPemohonId());
            System.out.println("\nID: " + p.getId() + " | Pemohon: " + pemohon.getName() + " | Menu: " + p.getMenuMakan());
            
            List<PermintaanDetail> details = detailDao.getByPermintaanId(p.getId());
            System.out.println("  Bahan yang diminta:");
            for (PermintaanDetail d : details) {
                BahanBaku b = bahanDao.get(d.getBahanId());
                System.out.println("   - " + b.getNama() + ": " + d.getJumlahDiminta() + " " + b.getSatuan() + " (Stok Gudang: " + b.getJumlah() + ")");
            }

            System.out.print("Aksi (1: Setujui, 2: Tolak, 0: Skip): ");
            int aksi = Integer.parseInt(scanner.nextLine());

            if (aksi == 1) {
                // Logika Approve & Kurangi Stok
                boolean stokCukup = true;
                for (PermintaanDetail d : details) {
                    BahanBaku b = bahanDao.get(d.getBahanId());
                    if (b.getJumlah() < d.getJumlahDiminta()) {
                        stokCukup = false;
                        System.out.println("Gagal! Stok " + b.getNama() + " tidak cukup.");
                        break;
                    }
                }

                if (stokCukup) {
                    for (PermintaanDetail d : details) {
                        BahanBaku b = bahanDao.get(d.getBahanId());
                        b.setJumlah(b.getJumlah() - d.getJumlahDiminta());
                        if (b.getJumlah() <= 0) b.setStatus("habis");
                        bahanDao.update(b);
                    }
                    p.setStatus("disetujui");
                    permintaanDao.update(p);
                    System.out.println("Permintaan Disetujui & Stok Dikurangi.");
                }

            } else if (aksi == 2) {
                p.setStatus("ditolak");
                permintaanDao.update(p);
                System.out.println("Permintaan Ditolak.");
            }
        }
    }
}