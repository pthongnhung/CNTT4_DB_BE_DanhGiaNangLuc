-- F2. Doanh thu theo ngày chiếu (xem đề). Viết MỘT câu SELECT bên dưới, kết thúc bằng dấu ;
select s.show_date as "ngay_chieu",
       coalesce(sum(b.quantity), 0) as "so_luot_dat_ve",
       coalesce(sum(b.total_amount), 0) as "doanh_thu"
from movies m
         left join showtimes s on s.movie_id = m.id
         left join bookings b on b.showtime_id = s.id
    and b.status = upper('CONFIRMED')
group by s.show_date
order by s.show_date asc;