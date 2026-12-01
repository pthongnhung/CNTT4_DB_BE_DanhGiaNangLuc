-- I3. Vé đã xác nhận của các suất ngày 05/12/2026 (xem đề). Viết MỘT câu SELECT bên dưới, kết thúc bằng dấu ;
select b.id as "booking_id",
       m.title as "title",
       s.start_time as "start_time",
       b.quantity as "quantity",

from bookings b
         join customers c on c.id = b.customer_id
         join showtimes s on s.id = b.showtime_id
         join movies m on m.id = s.movie_id
where s.start_time >= TIMESTAMP '2026-12-05 00:00:00'
  and s.start_time <  TIMESTAMP '2026-12-06 00:00:00'
  and b.status = 'CONFIRMED'
order by s.start_time ASC, b.booking_id ASC;