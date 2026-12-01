-- F3. Phòng có nhiều suất chiếu (xem đề). Viết MỘT câu SELECT bên dưới, kết thúc bằng dấu ;
select r.name as "room_name",
       count(s.id) as "so_suat_chieu"
        r.avaliable_seats as "so_ghe_trong"
from rooms r
        left join showtimes s on s.room_id = r.id
        group by r.id, r.name, r.avaliable_seats
order by so_suat_chieu desc ,r.name asc;