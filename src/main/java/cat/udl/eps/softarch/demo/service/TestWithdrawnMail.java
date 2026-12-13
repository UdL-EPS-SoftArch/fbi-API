package cat.udl.eps.softarch.demo.service;

import java.time.LocalDate;

record TestWithdrawnMail(String email, String title, String reason, LocalDate date) {}
