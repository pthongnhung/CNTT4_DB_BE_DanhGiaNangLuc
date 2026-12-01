-- F1. Lệnh CREATE TABLE refunds (xem đề). Chỉ tạo bảng refunds, không sửa bảng có sẵn.
create table refunds (
                         id bigint auto_increment primary key,
                         booking_id bigint not null,
                         amount bigint check ( amount > 0),
                         reason varchar(255) not null,
                         status varchar(20) not null check (status in ('PENDING', 'APPROVED', 'REJECTED')),
                         created_at timestamp not null default current_timestamp,
                         constraint fk_refunds_booking foreign key (booking_id) references bookings (id),

);
